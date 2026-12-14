package com.splitwise.service;

import com.splitwise.service.DebtSimplifier.Transfer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DebtSimplifierTest {

    private static Map<Long, BigDecimal> balances(Object... pairs) {
        Map<Long, BigDecimal> m = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put((Long) pairs[i], new BigDecimal((String) pairs[i + 1]));
        return m;
    }

    @Test
    void settledGroup_hasNoTransfers() {
        assertTrue(DebtSimplifier.simplify(balances(1L, "0.00", 2L, "0.00")).isEmpty());
    }

    @Test
    void twoPeople_singleTransfer() {
        List<Transfer> t = DebtSimplifier.simplify(balances(1L, "10.00", 2L, "-10.00"));
        assertEquals(1, t.size());
        assertEquals(new Transfer(2L, 1L, new BigDecimal("10.00")), t.get(0));
    }

    @Test
    void transfersReproduceEveryonesNetBalance_andStayWithinNMinusOne() {
        Map<Long, BigDecimal> b = balances(1L, "50.00", 2L, "-30.00", 3L, "-10.00", 4L, "-10.00");
        List<Transfer> transfers = DebtSimplifier.simplify(b);
        assertTrue(transfers.size() <= 3);

        Map<Long, BigDecimal> net = new HashMap<>();
        for (Transfer t : transfers) {
            net.merge(t.to(), t.amount(), BigDecimal::add);
            net.merge(t.from(), t.amount().negate(), BigDecimal::add);
        }
        b.forEach((user, expected) -> assertEquals(0, expected.compareTo(net.getOrDefault(user, BigDecimal.ZERO))));
    }

    @Test
    void chainOfDebts_collapsesToDirectPayment() {
        // A owes B 10, B owes C 10  =>  A (-10), B (0), C (+10)  =>  A pays C directly
        List<Transfer> t = DebtSimplifier.simplify(balances(1L, "-10.00", 2L, "0.00", 3L, "10.00"));
        assertEquals(List.of(new Transfer(1L, 3L, new BigDecimal("10.00"))), t);
    }
}
