package com.splitwise.service;

import java.math.BigDecimal;
import java.util.*;

/**
 * Debt simplification from net balances (positive = is owed, negative = owes).
 * Greedy: repeatedly settle the biggest debtor against the biggest creditor. That produces at most
 * (people with a non-zero balance - 1) payments. Finding the true minimum is NP-hard, and this greedy
 * result is what most Splitwise-style apps ship.
 */
public final class DebtSimplifier {
    public record Transfer(Long from, Long to, BigDecimal amount) {}

    private record Entry(Long userId, BigDecimal amount) {}

    private DebtSimplifier() {}

    public static List<Transfer> simplify(Map<Long, BigDecimal> balances) {
        Comparator<Entry> biggestFirst = Comparator.<Entry, BigDecimal>comparing(Entry::amount).reversed()
                .thenComparing(Entry::userId);
        PriorityQueue<Entry> creditors = new PriorityQueue<>(biggestFirst);
        PriorityQueue<Entry> debtors = new PriorityQueue<>(biggestFirst);

        balances.forEach((id, b) -> {
            if (b.signum() > 0) creditors.add(new Entry(id, b));
            else if (b.signum() < 0) debtors.add(new Entry(id, b.negate()));
        });

        List<Transfer> transfers = new ArrayList<>();
        while (!creditors.isEmpty() && !debtors.isEmpty()) {
            Entry creditor = creditors.poll();
            Entry debtor = debtors.poll();
            BigDecimal amount = creditor.amount().min(debtor.amount());
            transfers.add(new Transfer(debtor.userId(), creditor.userId(), amount));

            BigDecimal creditLeft = creditor.amount().subtract(amount);
            BigDecimal debtLeft = debtor.amount().subtract(amount);
            if (creditLeft.signum() > 0) creditors.add(new Entry(creditor.userId(), creditLeft));
            if (debtLeft.signum() > 0) debtors.add(new Entry(debtor.userId(), debtLeft));
        }
        return transfers;
    }
}
