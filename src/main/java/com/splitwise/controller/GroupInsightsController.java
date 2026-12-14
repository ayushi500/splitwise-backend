package com.splitwise.controller;

import com.splitwise.dto.Dtos.*;
import com.splitwise.security.CurrentUser;
import com.splitwise.service.ActivityService;
import com.splitwise.service.BalanceService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/groups/{groupId}")
@RequiredArgsConstructor
@Tag(name = "Balances & Activity")
public class GroupInsightsController {
    private final BalanceService balances;
    private final ActivityService activity;

    @GetMapping("/balances")
    public List<BalanceResponse> balances(@CurrentUser Long userId, @PathVariable Long groupId) {
        return balances.groupBalances(groupId, userId);
    }

    @GetMapping("/balances/simplified")
    public List<TransferResponse> simplified(@CurrentUser Long userId, @PathVariable Long groupId) {
        return balances.simplified(groupId, userId);
    }

    @GetMapping("/activity")
    public PageResponse<ActivityResponse> activity(@CurrentUser Long userId, @PathVariable Long groupId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return activity.list(groupId, userId, pageable);
    }
}
