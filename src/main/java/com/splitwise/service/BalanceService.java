package com.splitwise.service;

import com.splitwise.domain.AppUser;
import com.splitwise.domain.ExpenseGroup;
import com.splitwise.domain.MemberBalance;
import com.splitwise.dto.Dtos.*;
import com.splitwise.repository.GroupRepository;
import com.splitwise.repository.MemberBalanceRepository;
import com.splitwise.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Reads the pre-computed member_balances rows; nothing here scans the expense table. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BalanceService {
    private final GroupAccessService access;
    private final MemberBalanceRepository balances;
    private final UserRepository users;
    private final GroupRepository groups;

    public List<BalanceResponse> groupBalances(Long groupId, Long userId) {
        access.requireMember(groupId, userId);
        List<MemberBalance> rows = balances.findByGroupId(groupId);
        Map<Long, String> names = names(rows);
        return rows.stream()
                .sorted(Comparator.comparing(MemberBalance::getUserId))
                .map(b -> new BalanceResponse(b.getUserId(), names.get(b.getUserId()), b.getBalance()))
                .toList();
    }

    public List<TransferResponse> simplified(Long groupId, Long userId) {
        access.requireMember(groupId, userId);
        List<MemberBalance> rows = balances.findByGroupId(groupId);
        Map<Long, String> names = names(rows);
        Map<Long, BigDecimal> net = rows.stream().collect(Collectors.toMap(MemberBalance::getUserId, MemberBalance::getBalance));
        return DebtSimplifier.simplify(net).stream()
                .map(t -> new TransferResponse(t.from(), names.get(t.from()), t.to(), names.get(t.to()), t.amount()))
                .toList();
    }

    public List<MyGroupBalance> myBalances(Long userId) {
        List<MemberBalance> rows = balances.findByUserId(userId);
        Map<Long, String> groupNames = groups.findAllById(rows.stream().map(MemberBalance::getGroupId).toList()).stream()
                .collect(Collectors.toMap(ExpenseGroup::getId, ExpenseGroup::getName));
        return rows.stream()
                .map(b -> new MyGroupBalance(b.getGroupId(), groupNames.get(b.getGroupId()), b.getBalance()))
                .toList();
    }

    private Map<Long, String> names(List<MemberBalance> rows) {
        return users.findAllById(rows.stream().map(MemberBalance::getUserId).toList()).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getName, (a, b) -> a));
    }
}
