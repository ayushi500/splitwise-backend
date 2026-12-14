package com.splitwise.controller;

import com.splitwise.dto.Dtos.*;
import com.splitwise.security.CurrentUser;
import com.splitwise.service.ExpenseService;
import com.splitwise.service.ExpenseService.ExpenseFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/groups/{groupId}/expenses")
@RequiredArgsConstructor
@Tag(name = "Expenses")
public class ExpenseController {
    private final ExpenseService expenses;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add an expense",
            description = "Send an Idempotency-Key header so a retried request returns the original expense instead of creating a duplicate.")
    public ExpenseResponse create(@CurrentUser Long userId, @PathVariable Long groupId,
                                  @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                  @Valid @RequestBody ExpenseRequest req) {
        return expenses.create(groupId, userId, idempotencyKey, req);
    }

    @GetMapping
    @Operation(summary = "List a group's expenses (paginated, filterable)")
    public PageResponse<ExpenseResponse> list(@CurrentUser Long userId, @PathVariable Long groupId,
            @RequestParam(required = false) Long paidBy,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return expenses.list(groupId, userId, new ExpenseFilter(paidBy, from, to, minAmount, maxAmount, q), pageable);
    }

    @GetMapping("/{expenseId}")
    public ExpenseResponse get(@CurrentUser Long userId, @PathVariable Long groupId, @PathVariable Long expenseId) {
        return expenses.get(groupId, expenseId, userId);
    }

    @PutMapping("/{expenseId}")
    public ExpenseResponse update(@CurrentUser Long userId, @PathVariable Long groupId, @PathVariable Long expenseId,
                                  @Valid @RequestBody ExpenseRequest req) {
        return expenses.update(groupId, expenseId, userId, req);
    }

    @DeleteMapping("/{expenseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUser Long userId, @PathVariable Long groupId, @PathVariable Long expenseId) {
        expenses.delete(groupId, expenseId, userId);
    }
}
