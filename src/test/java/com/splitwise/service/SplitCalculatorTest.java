package com.splitwise.service;

import com.splitwise.domain.SplitType;
import com.splitwise.dto.Dtos.SplitInput;
import com.splitwise.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SplitCalculatorTest {

    private static List<SplitInput> users(Long... ids) {
        return Arrays.stream(ids).map(id -> new SplitInput(id, null)).toList();
    }

    private static SplitInput of(Long id, String value) {
        return new SplitInput(id, new BigDecimal(value));
    }

    private static BigDecimal sum(Map<Long, BigDecimal> m) {
        return m.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void equalSplit_hundredAmongThree_leftoverPaisaGoesToLowestUserId() {
        Map<Long, BigDecimal> r = SplitCalculator.calculate(SplitType.EQUAL, new BigDecimal("100.00"), users(3L, 1L, 2L));
        assertEquals(new BigDecimal("33.34"), r.get(1L));
        assertEquals(new BigDecimal("33.33"), r.get(2L));
        assertEquals(new BigDecimal("33.33"), r.get(3L));
        assertEquals(new BigDecimal("100.00"), sum(r));
    }

    @Test
    void equalSplit_onePaisaAmongTwo() {
        Map<Long, BigDecimal> r = SplitCalculator.calculate(SplitType.EQUAL, new BigDecimal("0.01"), users(1L, 2L));
        assertEquals(new BigDecimal("0.01"), r.get(1L));
        assertEquals(new BigDecimal("0.00"), r.get(2L));
    }

    @Test
    void exactSplit_valid() {
        Map<Long, BigDecimal> r = SplitCalculator.calculate(SplitType.EXACT, new BigDecimal("90.50"),
                List.of(of(1L, "50.25"), of(2L, "40.25")));
        assertEquals(new BigDecimal("90.50"), sum(r));
    }

    @Test
    void exactSplit_sumMismatch_rejected() {
        assertThrows(ApiException.class, () -> SplitCalculator.calculate(SplitType.EXACT, new BigDecimal("100.00"),
                List.of(of(1L, "50.00"), of(2L, "49.99"))));
    }

    @Test
    void percentageSplit_leftoverPaiseDistributed_totalStaysExact() {
        Map<Long, BigDecimal> r = SplitCalculator.calculate(SplitType.PERCENTAGE, new BigDecimal("10.00"),
                List.of(of(1L, "33.33"), of(2L, "33.33"), of(3L, "33.34")));
        assertEquals(new BigDecimal("10.00"), sum(r));
        assertEquals(new BigDecimal("3.34"), r.get(1L));   // 3.333 rounded down + 1 leftover paisa
    }

    @Test
    void percentageSplit_notHundred_rejected() {
        assertThrows(ApiException.class, () -> SplitCalculator.calculate(SplitType.PERCENTAGE, new BigDecimal("100.00"),
                List.of(of(1L, "60"), of(2L, "30"))));
    }

    @Test
    void duplicateParticipant_rejected() {
        assertThrows(ApiException.class,
                () -> SplitCalculator.calculate(SplitType.EQUAL, new BigDecimal("10.00"), users(1L, 1L)));
    }

    @Test
    void moreThanTwoDecimals_rejected() {
        assertThrows(ApiException.class,
                () -> SplitCalculator.calculate(SplitType.EQUAL, new BigDecimal("10.001"), users(1L, 2L)));
    }
}
