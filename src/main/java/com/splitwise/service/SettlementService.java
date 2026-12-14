package com.splitwise.service;

import com.splitwise.domain.Settlement;
import com.splitwise.dto.Dtos.*;
import com.splitwise.exception.ApiException;
import com.splitwise.repository.GroupMemberRepository;
import com.splitwise.repository.SettlementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class SettlementService {
    private final GroupAccessService access;
    private final GroupMemberRepository members;
    private final SettlementRepository settlements;
    private final BalanceLedger ledger;
    private final ActivityService activity;

    /** Records "payer paid payee <amount>" outside the app. Payer's balance goes up, payee's goes down. */
    @Transactional
    public SettlementResponse create(Long groupId, Long userId, SettlementRequest req) {
        access.requireMember(groupId, userId);
        if (req.payerId().equals(req.payeeId())) throw ApiException.badRequest("Payer and payee must be different");
        if (!userId.equals(req.payerId()) && !userId.equals(req.payeeId())) {
            throw ApiException.forbidden("Only the payer or the payee can record a settlement");
        }
        if (!members.existsByGroupIdAndUserId(groupId, req.payerId())
                || !members.existsByGroupIdAndUserId(groupId, req.payeeId())) {
            throw ApiException.badRequest("Payer and payee must both be group members");
        }
        BigDecimal amount = req.amount().setScale(2);

        Settlement s = new Settlement();
        s.setGroupId(groupId);
        s.setPayerId(req.payerId());
        s.setPayeeId(req.payeeId());
        s.setAmount(amount);
        s.setNote(req.note());
        s.setCreatedBy(userId);
        s = settlements.save(s);

        ledger.apply(groupId, BalanceLedger.settlementDelta(req.payerId(), req.payeeId(), amount));
        activity.log(groupId, userId, "SETTLEMENT_CREATED", "SETTLEMENT", s.getId(),
                "User " + req.payerId() + " paid user " + req.payeeId() + " " + amount);
        return SettlementResponse.from(s);
    }

    @Transactional(readOnly = true)
    public PageResponse<SettlementResponse> list(Long groupId, Long userId, Long involvingUserId, Pageable pageable) {
        access.requireMember(groupId, userId);
        var page = involvingUserId == null
                ? settlements.findByGroupId(groupId, pageable)
                : settlements.findByGroupIdAndUser(groupId, involvingUserId, pageable);
        return PageResponse.from(page.map(SettlementResponse::from));
    }
}
