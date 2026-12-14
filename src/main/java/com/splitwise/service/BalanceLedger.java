package com.splitwise.service;

import com.splitwise.domain.MemberBalance;
import com.splitwise.exception.ApiException;
import com.splitwise.repository.MemberBalanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Keeps the per-member running balance in sync. Balances are updated incrementally inside the same
 * transaction as the expense/settlement, so reads never need to re-scan the expense table.
 *
 * Concurrency: the affected balance rows are locked with SELECT ... FOR UPDATE (in userId order to avoid
 * deadlocks), and MemberBalance also carries @Version as a second line of defence.
 */
@Component
@RequiredArgsConstructor
public class BalanceLedger {
    private final MemberBalanceRepository balances;

    /** Payer gains the full amount, every participant loses their share. sign = +1 to apply, -1 to reverse. */
    public static Map<Long, BigDecimal> expenseDelta(Long paidBy, BigDecimal total, Map<Long, BigDecimal> splits, int sign) {
        BigDecimal s = BigDecimal.valueOf(sign);
        Map<Long, BigDecimal> delta = new HashMap<>();
        delta.merge(paidBy, total.multiply(s), BigDecimal::add);
        splits.forEach((user, amount) -> delta.merge(user, amount.multiply(s).negate(), BigDecimal::add));
        return delta;
    }

    public static Map<Long, BigDecimal> settlementDelta(Long payer, Long payee, BigDecimal amount) {
        Map<Long, BigDecimal> delta = new HashMap<>();
        delta.put(payer, amount);
        delta.put(payee, amount.negate());
        return delta;
    }

    public static void mergeInto(Map<Long, BigDecimal> target, Map<Long, BigDecimal> other) {
        other.forEach((k, v) -> target.merge(k, v, BigDecimal::add));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(Long groupId, Map<Long, BigDecimal> delta) {
        if (delta.isEmpty()) return;
        List<MemberBalance> rows = balances.lockAll(groupId, new TreeSet<>(delta.keySet()));
        if (rows.size() != delta.size()) throw ApiException.conflict("Balance record missing for a participant");
        for (MemberBalance row : rows) {
            row.setBalance(row.getBalance().add(delta.get(row.getUserId())));
        }
    }
}
