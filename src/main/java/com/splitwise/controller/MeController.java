package com.splitwise.controller;

import com.splitwise.dto.Dtos.*;
import com.splitwise.security.CurrentUser;
import com.splitwise.service.BalanceService;
import com.splitwise.service.ExpenseService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.PageRequest;

import java.util.List;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
@Tag(name = "Current user")
public class MeController {
    private final ExpenseService expenses;
    private final BalanceService balances;

    @GetMapping("/expenses")
    public PageResponse<ExpenseResponse> myExpenses(
            @CurrentUser Long userId,
            @PageableDefault(size = 20) Pageable pageable) {

        Pageable safePageable = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        return expenses.listForUser(userId, safePageable);
    }

    @GetMapping("/balances")
    public List<MyGroupBalance> myBalances(@CurrentUser Long userId) {
        return balances.myBalances(userId);
    }
}
