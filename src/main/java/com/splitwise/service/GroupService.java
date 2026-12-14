package com.splitwise.service;

import com.splitwise.domain.*;
import com.splitwise.dto.Dtos.*;
import com.splitwise.exception.ApiException;
import com.splitwise.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GroupService {
    private final GroupRepository groups;
    private final GroupMemberRepository members;
    private final MemberBalanceRepository balances;
    private final UserRepository users;
    private final GroupAccessService access;
    private final ActivityService activity;

    @Transactional
    public GroupResponse create(Long userId, GroupRequest req) {
        ExpenseGroup g = new ExpenseGroup();
        g.setName(req.name().trim());
        g.setDescription(req.description());
        g.setCreatedBy(userId);
        g = groups.save(g);
        addMemberRow(g.getId(), userId, Role.ADMIN);
        activity.log(g.getId(), userId, "GROUP_CREATED", "GROUP", g.getId(), "Created group '" + g.getName() + "'");
        return toResponse(g, Role.ADMIN);
    }

    @Transactional(readOnly = true)
    public PageResponse<GroupResponse> list(Long userId, Pageable pageable) {
        Map<Long, Role> roles = members.findByUserId(userId).stream()
                .collect(Collectors.toMap(GroupMember::getGroupId, GroupMember::getRole));
        return PageResponse.from(groups.findForUser(userId, pageable).map(g -> toResponse(g, roles.get(g.getId()))));
    }

    @Transactional(readOnly = true)
    public GroupResponse get(Long groupId, Long userId) {
        GroupMember me = access.requireMember(groupId, userId);
        return toResponse(access.getGroup(groupId), me.getRole());
    }

    @Transactional
    public GroupResponse update(Long groupId, Long userId, GroupRequest req) {
        GroupMember me = access.requireAdmin(groupId, userId);
        ExpenseGroup g = access.getGroup(groupId);
        g.setName(req.name().trim());
        g.setDescription(req.description());
        groups.save(g);
        activity.log(groupId, userId, "GROUP_UPDATED", "GROUP", groupId, "Renamed/updated group to '" + g.getName() + "'");
        return toResponse(g, me.getRole());
    }

    @Transactional
    public void delete(Long groupId, Long userId) {
        access.requireAdmin(groupId, userId);
        boolean unsettled = balances.findByGroupId(groupId).stream().anyMatch(b -> b.getBalance().signum() != 0);
        if (unsettled) throw ApiException.conflict("Settle all balances before deleting the group");
        groups.delete(access.getGroup(groupId));   // children are removed by ON DELETE CASCADE
    }

    @Transactional(readOnly = true)
    public List<MemberResponse> listMembers(Long groupId, Long userId) {
        access.requireMember(groupId, userId);
        List<GroupMember> ms = members.findByGroupId(groupId);
        Map<Long, AppUser> byId = users.findAllById(ms.stream().map(GroupMember::getUserId).toList()).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));
        return ms.stream()
                .map(m -> new MemberResponse(m.getUserId(), byId.get(m.getUserId()).getName(),
                        byId.get(m.getUserId()).getEmail(), m.getRole(), m.getJoinedAt()))
                .toList();
    }

    @Transactional
    public MemberResponse addMember(Long groupId, Long actorId, String email) {
        access.requireAdmin(groupId, actorId);
        AppUser target = users.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> ApiException.notFound("No registered user with that email"));
        if (members.existsByGroupIdAndUserId(groupId, target.getId())) {
            throw ApiException.conflict("User is already a member of this group");
        }
        GroupMember m = addMemberRow(groupId, target.getId(), Role.MEMBER);
        activity.log(groupId, actorId, "MEMBER_ADDED", "USER", target.getId(), "Added " + target.getName());
        return new MemberResponse(target.getId(), target.getName(), target.getEmail(), m.getRole(), m.getJoinedAt());
    }

    @Transactional
    public void removeMember(Long groupId, Long actorId, Long targetId) {
        GroupMember actor = access.requireMember(groupId, actorId);
        if (!actorId.equals(targetId) && actor.getRole() != Role.ADMIN) {
            throw ApiException.forbidden("Only group admins can remove other members");
        }
        GroupMember target = members.findByGroupIdAndUserId(groupId, targetId)
                .orElseThrow(() -> ApiException.notFound("Member not found"));
        BigDecimal balance = balances.findByGroupIdAndUserId(groupId, targetId)
                .map(MemberBalance::getBalance).orElse(BigDecimal.ZERO);
        if (balance.signum() != 0) throw ApiException.conflict("Member has an unsettled balance of " + balance);
        if (target.getRole() == Role.ADMIN && members.countByGroupIdAndRole(groupId, Role.ADMIN) <= 1) {
            throw ApiException.conflict("Cannot remove the last admin");
        }
        members.delete(target);
        activity.log(groupId, actorId, "MEMBER_REMOVED", "USER", targetId, "Removed user " + targetId);
    }

    @Transactional
    public MemberResponse changeRole(Long groupId, Long actorId, Long targetId, Role role) {
        access.requireAdmin(groupId, actorId);
        GroupMember target = members.findByGroupIdAndUserId(groupId, targetId)
                .orElseThrow(() -> ApiException.notFound("Member not found"));
        if (target.getRole() == Role.ADMIN && role == Role.MEMBER
                && members.countByGroupIdAndRole(groupId, Role.ADMIN) <= 1) {
            throw ApiException.conflict("Cannot demote the last admin");
        }
        target.setRole(role);
        members.save(target);
        AppUser u = users.findById(targetId).orElseThrow();
        activity.log(groupId, actorId, "ROLE_CHANGED", "USER", targetId, u.getName() + " is now " + role);
        return new MemberResponse(u.getId(), u.getName(), u.getEmail(), role, target.getJoinedAt());
    }

    private GroupMember addMemberRow(Long groupId, Long userId, Role role) {
        GroupMember m = new GroupMember();
        m.setGroupId(groupId);
        m.setUserId(userId);
        m.setRole(role);
        m = members.save(m);
        if (balances.findByGroupIdAndUserId(groupId, userId).isEmpty()) {
            MemberBalance b = new MemberBalance();
            b.setGroupId(groupId);
            b.setUserId(userId);
            balances.save(b);
        }
        return m;
    }

    private GroupResponse toResponse(ExpenseGroup g, Role myRole) {
        return new GroupResponse(g.getId(), g.getName(), g.getDescription(), g.getCreatedBy(), g.getCreatedAt(), myRole);
    }
}
