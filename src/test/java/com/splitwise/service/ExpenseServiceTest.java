package com.splitwise.service;

import com.splitwise.domain.*;
import com.splitwise.dto.Dtos.*;
import com.splitwise.exception.ApiException;
import com.splitwise.repository.*;
import com.splitwise.util.Hashes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {
    @Mock GroupAccessService access;
    @Mock GroupMemberRepository members;
    @Mock ExpenseRepository expenses;
    @Mock ExpenseSplitRepository splitRepo;
    @Mock IdempotencyKeyRepository idemKeys;
    @Mock ActivityService activity;
    @Mock BalanceLedger ledger;
    @InjectMocks ExpenseService service;

    private static GroupMember member(Long groupId, Long userId, Role role) {
        GroupMember m = new GroupMember();
        m.setGroupId(groupId);
        m.setUserId(userId);
        m.setRole(role);
        return m;
    }

    private static ExpenseRequest request(Long paidBy) {
        return new ExpenseRequest("Dinner", new BigDecimal("100.00"), paidBy, SplitType.EQUAL,
                List.of(new SplitInput(1L, null), new SplitInput(2L, null)), null);
    }

    @Test
    void create_withReusedIdempotencyKey_returnsOriginalWithoutSideEffects() {
        ExpenseRequest req = request(1L);
        IdempotencyKey key = new IdempotencyKey();
        key.setGroupId(10L);
        key.setExpenseId(77L);
        key.setRequestHash(Hashes.sha256(req.toString()));

        Expense original = new Expense();
        original.setId(77L);
        original.setGroupId(10L);
        original.setDescription("Dinner");
        original.setAmount(new BigDecimal("100.00"));
        original.setPaidBy(1L);
        original.setSplitType(SplitType.EQUAL);
        original.setCreatedBy(1L);

        when(idemKeys.findByUserIdAndIdemKey(1L, "k1")).thenReturn(Optional.of(key));
        when(expenses.findById(77L)).thenReturn(Optional.of(original));
        when(splitRepo.findByExpenseId(77L)).thenReturn(List.of());

        ExpenseResponse res = service.create(10L, 1L, "k1", req);

        assertEquals(77L, res.id());
        verify(expenses, never()).save(any());
        verify(ledger, never()).apply(any(), any());
        verify(activity, never()).log(any(), any(), any(), any(), any(), any());
    }

    @Test
    void create_withKeyReusedForDifferentPayload_isConflict() {
        IdempotencyKey key = new IdempotencyKey();
        key.setGroupId(10L);
        key.setExpenseId(77L);
        key.setRequestHash("some-other-hash");
        when(idemKeys.findByUserIdAndIdemKey(1L, "k1")).thenReturn(Optional.of(key));

        ApiException ex = assertThrows(ApiException.class, () -> service.create(10L, 1L, "k1", request(1L)));
        assertEquals(409, ex.getStatus().value());
    }

    @Test
    void create_whenPayerIsNotAGroupMember_isRejectedAndNothingIsSaved() {
        when(members.findByGroupId(10L)).thenReturn(List.of(member(10L, 1L, Role.ADMIN), member(10L, 2L, Role.MEMBER)));

        ApiException ex = assertThrows(ApiException.class, () -> service.create(10L, 1L, null, request(99L)));

        assertEquals(400, ex.getStatus().value());
        verify(expenses, never()).save(any());
        verify(ledger, never()).apply(any(), any());
    }

    @Test
    void delete_byMemberWhoIsNeitherCreatorNorAdmin_isForbidden() {
        Expense e = new Expense();
        e.setId(5L);
        e.setGroupId(10L);
        e.setCreatedBy(1L);
        when(access.requireMember(10L, 2L)).thenReturn(member(10L, 2L, Role.MEMBER));
        when(expenses.findByIdAndGroupIdAndDeletedFalse(5L, 10L)).thenReturn(Optional.of(e));

        ApiException ex = assertThrows(ApiException.class, () -> service.delete(10L, 5L, 2L));

        assertEquals(403, ex.getStatus().value());
        verify(ledger, never()).apply(any(), any());
    }
}
