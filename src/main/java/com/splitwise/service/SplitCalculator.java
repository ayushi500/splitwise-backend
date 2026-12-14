package com.splitwise.service;

import com.splitwise.domain.SplitType;
import com.splitwise.dto.Dtos.SplitInput;
import com.splitwise.exception.ApiException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Turns a total and a split definition into exact per-user amounts (scale 2, i.e. paise).
 *
 * Leftover-paise rule: every share is rounded DOWN to the paisa, then the remaining paise are handed out
 * one each to participants in ascending userId order. So Rs.100 among 3 users gives 33.34 / 33.33 / 33.33
 * and the shares always add up to the total exactly.
 */
public final class SplitCalculator {
    private static final BigDecimal PAISA = new BigDecimal("0.01");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private SplitCalculator() {}

    public static Map<Long, BigDecimal> calculate(SplitType type, BigDecimal total, List<SplitInput> inputs) {
        if (inputs == null || inputs.isEmpty()) throw ApiException.badRequest("At least one participant is required");
        if (total == null || total.signum() <= 0) throw ApiException.badRequest("Amount must be positive");
        if (total.scale() > 2) throw ApiException.badRequest("Amount can have at most 2 decimal places");
        total = total.setScale(2);

        List<SplitInput> sorted = inputs.stream().sorted(Comparator.comparing(SplitInput::userId)).toList();
        long distinct = sorted.stream().map(SplitInput::userId).distinct().count();
        if (distinct != sorted.size()) throw ApiException.badRequest("A participant appears more than once");

        return switch (type) {
            case EQUAL -> equal(total, sorted);
            case EXACT -> exact(total, sorted);
            case PERCENTAGE -> percentage(total, sorted);
        };
    }

    private static Map<Long, BigDecimal> equal(BigDecimal total, List<SplitInput> users) {
        BigDecimal n = BigDecimal.valueOf(users.size());
        BigDecimal base = total.divide(n, 2, RoundingMode.DOWN);
        int extraPaise = total.subtract(base.multiply(n)).movePointRight(2).intValueExact();
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        int i = 0;
        for (SplitInput u : users) {
            result.put(u.userId(), i < extraPaise ? base.add(PAISA) : base);
            i++;
        }
        return result;
    }

    private static Map<Long, BigDecimal> exact(BigDecimal total, List<SplitInput> users) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        BigDecimal sum = BigDecimal.ZERO;
        for (SplitInput u : users) {
            BigDecimal v = u.value();
            if (v == null || v.signum() <= 0) throw ApiException.badRequest("Exact split needs a positive amount for user " + u.userId());
            if (v.scale() > 2) throw ApiException.badRequest("Split amounts can have at most 2 decimal places");
            result.put(u.userId(), v.setScale(2));
            sum = sum.add(v);
        }
        if (sum.compareTo(total) != 0) {
            throw ApiException.badRequest("Splits add up to " + sum.setScale(2) + " but the expense total is " + total);
        }
        return result;
    }

    private static Map<Long, BigDecimal> percentage(BigDecimal total, List<SplitInput> users) {
        BigDecimal pctSum = BigDecimal.ZERO;
        for (SplitInput u : users) {
            BigDecimal p = u.value();
            if (p == null || p.signum() <= 0) throw ApiException.badRequest("Percentage split needs a positive percentage for user " + u.userId());
            if (p.scale() > 2) throw ApiException.badRequest("Percentages can have at most 2 decimal places");
            pctSum = pctSum.add(p);
        }
        if (pctSum.compareTo(HUNDRED) != 0) {
            throw ApiException.badRequest("Percentages add up to " + pctSum + " but must add up to 100");
        }

        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        BigDecimal assigned = BigDecimal.ZERO;
        for (SplitInput u : users) {
            BigDecimal share = total.multiply(u.value()).divide(HUNDRED, 2, RoundingMode.DOWN);
            result.put(u.userId(), share);
            assigned = assigned.add(share);
        }
        int leftoverPaise = total.subtract(assigned).movePointRight(2).intValueExact();
        for (Map.Entry<Long, BigDecimal> e : result.entrySet()) {
            if (leftoverPaise-- <= 0) break;
            e.setValue(e.getValue().add(PAISA));
        }
        return result;
    }
}
