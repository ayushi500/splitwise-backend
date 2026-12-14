package com.splitwise.controller;

import com.splitwise.dto.Dtos.*;
import com.splitwise.security.CurrentUser;
import com.splitwise.service.SettlementService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/groups/{groupId}/settlements")
@RequiredArgsConstructor
@Tag(name = "Settlements")
public class SettlementController {
    private final SettlementService settlements;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SettlementResponse create(@CurrentUser Long userId, @PathVariable Long groupId,
                                     @Valid @RequestBody SettlementRequest req) {
        return settlements.create(groupId, userId, req);
    }

    @GetMapping
    public PageResponse<SettlementResponse> list(@CurrentUser Long userId, @PathVariable Long groupId,
            @RequestParam(required = false) Long involvingUserId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return settlements.list(groupId, userId, involvingUserId, pageable);
    }
}
