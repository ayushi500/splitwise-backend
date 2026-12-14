package com.splitwise.service;

import com.splitwise.domain.*;
import com.splitwise.dto.Dtos.*;
import com.splitwise.exception.ApiException;
import com.splitwise.repository.*;
import com.splitwise.util.Hashes;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

import com.splitwise.domain.Role;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@Service
@RequiredArgsConstructor
public class ExpenseService {
    private final GroupAccessService access;
    private final GroupMemberRepository members;
    private final ExpenseRepository expenses;
    private final ExpenseSplitRepository splitRepo;
    private final IdempotencyKeyRepository idemKeys;
    private final ActivityService activity;
    private final BalanceLedger ledger;

    public record ExpenseFilter(Long paidBy, LocalDate from, LocalDate to,
                                BigDecimal minAmount, BigDecimal maxAmount, String q) {}

    /**
     * Expense + splits + balance updates + idempotency record + audit row are written in ONE transaction:
     * either everything is saved or nothing is.
     */
    @Transactional
    public ExpenseResponse create(Long groupId, Long userId, String idemKey, ExpenseRequest req) {
        access.requireMember(groupId, userId);

        String requestHash = Hashes.sha256(req.toString());
        boolean useKey = idemKey != null && !idemKey.isBlank();
        if (useKey) {
            Optional<IdempotencyKey> existing = idemKeys.findByUserIdAndIdemKey(userId, idemKey);
            if (existing.isPresent()) {
                IdempotencyKey k = existing.get();
                if (!k.getGroupId().equals(groupId) || !k.getRequestHash().equals(requestHash)) {
                    throw ApiException.conflict("Idempotency-Key was already used with a different request");
                }
                Expense original = expenses.findById(k.getExpenseId())
                        .orElseThrow(() -> ApiException.notFound("Expense not found"));
                return ExpenseResponse.from(original, splitRepo.findByExpenseId(original.getId()));
            }
        }

        Map<Long, BigDecimal> splits = validateAndSplit(groupId, req);

        Expense e = new Expense();
        e.setGroupId(groupId);
        e.setDescription(req.description().trim());
        e.setAmount(req.amount().setScale(2));
        e.setPaidBy(req.paidBy());
        e.setSplitType(req.splitType());
        e.setCreatedBy(userId);
        e = expenses.save(e);
        saveSplits(e.getId(), splits);

        ledger.apply(groupId, BalanceLedger.expenseDelta(e.getPaidBy(), e.getAmount(), splits, +1));

        if (useKey) {
            IdempotencyKey k = new IdempotencyKey();
            k.setUserId(userId);
            k.setIdemKey(idemKey);
            k.setGroupId(groupId);
            k.setExpenseId(e.getId());
            k.setRequestHash(requestHash);
            idemKeys.saveAndFlush(k);   // unique(user_id, idem_key) makes a racing duplicate fail here
        }

        activity.log(groupId, userId, "EXPENSE_CREATED", "EXPENSE", e.getId(),
                "Added '" + e.getDescription() + "' for " + e.getAmount());
        return ExpenseResponse.from(e, splitRepo.findByExpenseId(e.getId()));
    }

    @Transactional
    public ExpenseResponse update(Long groupId, Long expenseId, Long userId, ExpenseRequest req) {
        GroupMember me = access.requireMember(groupId, userId);
        Expense e = load(groupId, expenseId);
        requireCanModify(e, me);
        if (req.version() != null && !req.version().equals(e.getVersion())) {
            throw ApiException.conflict("Expense was changed by someone else. Reload and retry.");
        }

        Map<Long, BigDecimal> newSplits = validateAndSplit(groupId, req);
        Map<Long, BigDecimal> oldSplits = splitMap(expenseId);

        // reverse the old effect and apply the new one as a single locked balance update
        Map<Long, BigDecimal> delta = BalanceLedger.expenseDelta(e.getPaidBy(), e.getAmount(), oldSplits, -1);
        String before = e.getDescription() + " " + e.getAmount();

        e.setDescription(req.description().trim());
        e.setAmount(req.amount().setScale(2));
        e.setPaidBy(req.paidBy());
        e.setSplitType(req.splitType());
        e.setUpdatedAt(Instant.now());
        BalanceLedger.mergeInto(delta, BalanceLedger.expenseDelta(e.getPaidBy(), e.getAmount(), newSplits, +1));
        ledger.apply(groupId, delta);

        splitRepo.deleteByExpenseId(expenseId);
        saveSplits(expenseId, newSplits);
        e = expenses.saveAndFlush(e);   // bumps @Version, a concurrent edit loses with 409

        activity.log(groupId, userId, "EXPENSE_UPDATED", "EXPENSE", expenseId,
                "Changed '" + before + "' to '" + e.getDescription() + " " + e.getAmount() + "'");
        return ExpenseResponse.from(e, splitRepo.findByExpenseId(expenseId));
    }

    /** Soft delete so history stays auditable; the balance effect is reversed. */
    @Transactional
    public void delete(Long groupId, Long expenseId, Long userId) {
        GroupMember me = access.requireMember(groupId, userId);
        Expense e = load(groupId, expenseId);
        requireCanModify(e, me);

        ledger.apply(groupId, BalanceLedger.expenseDelta(e.getPaidBy(), e.getAmount(), splitMap(expenseId), -1));
        e.setDeleted(true);
        e.setUpdatedAt(Instant.now());
        expenses.saveAndFlush(e);
        activity.log(groupId, userId, "EXPENSE_DELETED", "EXPENSE", expenseId,
                "Deleted '" + e.getDescription() + "' (" + e.getAmount() + ")");
    }

    @Transactional(readOnly = true)
    public ExpenseResponse get(Long groupId, Long expenseId, Long userId) {
        access.requireMember(groupId, userId);
        Expense e = load(groupId, expenseId);
        return ExpenseResponse.from(e, splitRepo.findByExpenseId(expenseId));
    }

    @Transactional(readOnly = true)
    public PageResponse<ExpenseResponse> list(Long groupId, Long userId, ExpenseFilter f, Pageable pageable) {
        access.requireMember(groupId, userId);
        Specification<Expense> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("groupId"), groupId));
            ps.add(cb.isFalse(root.get("deleted")));
            if (f.paidBy() != null) ps.add(cb.equal(root.get("paidBy"), f.paidBy()));
            if (f.from() != null) ps.add(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"),
                    f.from().atStartOfDay(ZoneOffset.UTC).toInstant()));
            if (f.to() != null) ps.add(cb.lessThan(root.<Instant>get("createdAt"),
                    f.to().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()));
            if (f.minAmount() != null) ps.add(cb.greaterThanOrEqualTo(root.<BigDecimal>get("amount"), f.minAmount()));
            if (f.maxAmount() != null) ps.add(cb.lessThanOrEqualTo(root.<BigDecimal>get("amount"), f.maxAmount()));
            if (f.q() != null && !f.q().isBlank()) {
                ps.add(cb.like(cb.lower(root.get("description")), "%" + f.q().trim().toLowerCase(Locale.ROOT) + "%"));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return PageResponse.from(toResponses(expenses.findAll(spec, pageable)));
    }

    /** Every expense (across groups) the user paid for or owes a share of. */
    @Transactional(readOnly = true)
    public PageResponse<ExpenseResponse> listForUser(Long userId, Pageable pageable) {
        if (pageable.getSort().stream()
                .anyMatch(order -> order.getProperty().isBlank()
                        || order.getProperty().equals("[]"))) {
            pageable = PageRequest.of(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    Sort.by(Sort.Direction.DESC, "createdAt")
            );
        }

        return PageResponse.from(toResponses(expenses.findInvolving(userId, pageable)));
    }

    // ---------- helpers ----------

    private Expense load(Long groupId, Long expenseId) {
        return expenses.findByIdAndGroupIdAndDeletedFalse(expenseId, groupId)
                .orElseThrow(() -> ApiException.notFound("Expense not found"));
    }

    private void requireCanModify(Expense e, GroupMember me) {
        if (!e.getCreatedBy().equals(me.getUserId()) && me.getRole() != Role.ADMIN) {
            throw ApiException.forbidden("Only the creator or a group admin can modify this expense");
        }
    }

    private Map<Long, BigDecimal> validateAndSplit(Long groupId, ExpenseRequest req) {
        Set<Long> memberIds = members.findByGroupId(groupId).stream()
                .map(GroupMember::getUserId).collect(Collectors.toSet());
        if (!memberIds.contains(req.paidBy())) throw ApiException.badRequest("Payer is not a member of this group");
        for (SplitInput s : req.splits()) {
            if (!memberIds.contains(s.userId())) {
                throw ApiException.badRequest("User " + s.userId() + " is not a member of this group");
            }
        }
        return SplitCalculator.calculate(req.splitType(), req.amount(), req.splits());
    }

    private void saveSplits(Long expenseId, Map<Long, BigDecimal> splits) {
        List<ExpenseSplit> rows = new ArrayList<>();
        splits.forEach((userId, amount) -> {
            ExpenseSplit s = new ExpenseSplit();
            s.setExpenseId(expenseId);
            s.setUserId(userId);
            s.setAmount(amount);
            rows.add(s);
        });
        splitRepo.saveAll(rows);
    }

    private Map<Long, BigDecimal> splitMap(Long expenseId) {
        return splitRepo.findByExpenseId(expenseId).stream()
                .collect(Collectors.toMap(ExpenseSplit::getUserId, ExpenseSplit::getAmount));
    }

    private Page<ExpenseResponse> toResponses(Page<Expense> page) {
        List<Long> ids = page.getContent().stream().map(Expense::getId).toList();
        Map<Long, List<ExpenseSplit>> byExpense = ids.isEmpty() ? Map.of()
                : splitRepo.findByExpenseIdIn(ids).stream().collect(Collectors.groupingBy(ExpenseSplit::getExpenseId));
        return page.map(e -> ExpenseResponse.from(e, byExpense.getOrDefault(e.getId(), List.of())));
    }
}
