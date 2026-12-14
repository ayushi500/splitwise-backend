package com.splitwise.controller;

import com.splitwise.dto.Dtos.*;
import com.splitwise.security.CurrentUser;
import com.splitwise.service.GroupService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/groups")
@RequiredArgsConstructor
@Tag(name = "Groups")
public class GroupController {
    private final GroupService groups;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GroupResponse create(@CurrentUser Long userId, @Valid @RequestBody GroupRequest req) {
        return groups.create(userId, req);
    }

    @GetMapping
    public PageResponse<GroupResponse> list(@CurrentUser Long userId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return groups.list(userId, pageable);
    }

    @GetMapping("/{groupId}")
    public GroupResponse get(@CurrentUser Long userId, @PathVariable Long groupId) {
        return groups.get(groupId, userId);
    }

    @PutMapping("/{groupId}")
    public GroupResponse update(@CurrentUser Long userId, @PathVariable Long groupId,
                                @Valid @RequestBody GroupRequest req) {
        return groups.update(groupId, userId, req);
    }

    @DeleteMapping("/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUser Long userId, @PathVariable Long groupId) {
        groups.delete(groupId, userId);
    }

    @GetMapping("/{groupId}/members")
    public List<MemberResponse> members(@CurrentUser Long userId, @PathVariable Long groupId) {
        return groups.listMembers(groupId, userId);
    }

    @PostMapping("/{groupId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public MemberResponse addMember(@CurrentUser Long userId, @PathVariable Long groupId,
                                    @Valid @RequestBody AddMemberRequest req) {
        return groups.addMember(groupId, userId, req.email());
    }

    @DeleteMapping("/{groupId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@CurrentUser Long userId, @PathVariable Long groupId, @PathVariable Long memberId) {
        groups.removeMember(groupId, userId, memberId);
    }

    @PutMapping("/{groupId}/members/{memberId}/role")
    public MemberResponse changeRole(@CurrentUser Long userId, @PathVariable Long groupId,
                                     @PathVariable Long memberId, @Valid @RequestBody RoleRequest req) {
        return groups.changeRole(groupId, userId, memberId, req.role());
    }
}
