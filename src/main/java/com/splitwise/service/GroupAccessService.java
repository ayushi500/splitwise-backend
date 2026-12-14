package com.splitwise.service;

import com.splitwise.domain.ExpenseGroup;
import com.splitwise.domain.GroupMember;
import com.splitwise.domain.Role;
import com.splitwise.exception.ApiException;
import com.splitwise.repository.GroupMemberRepository;
import com.splitwise.repository.GroupRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Authorization rules: only members can see a group, only admins can manage it. */
@Service
@RequiredArgsConstructor
public class GroupAccessService {
    private final GroupRepository groups;
    private final GroupMemberRepository members;

    public ExpenseGroup getGroup(Long groupId) {
        return groups.findById(groupId).orElseThrow(() -> ApiException.notFound("Group not found"));
    }

    /** Non-members get 404 so group existence is not leaked. */
    public GroupMember requireMember(Long groupId, Long userId) {
        return members.findByGroupIdAndUserId(groupId, userId)
                .orElseThrow(() -> ApiException.notFound("Group not found"));
    }

    public GroupMember requireAdmin(Long groupId, Long userId) {
        GroupMember m = requireMember(groupId, userId);
        if (m.getRole() != Role.ADMIN) throw ApiException.forbidden("Only group admins can do this");
        return m;
    }
}
