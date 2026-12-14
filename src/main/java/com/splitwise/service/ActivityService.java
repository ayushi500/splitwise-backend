package com.splitwise.service;

import com.splitwise.domain.ActivityLog;
import com.splitwise.dto.Dtos.ActivityResponse;
import com.splitwise.dto.Dtos.PageResponse;
import com.splitwise.repository.ActivityLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Audit trail. log() joins the caller's transaction, so an action and its audit row commit together. */
@Service
@RequiredArgsConstructor
public class ActivityService {
    private final ActivityLogRepository repo;
    private final GroupAccessService access;

    public void log(Long groupId, Long actorId, String action, String entityType, Long entityId, String details) {
        ActivityLog a = new ActivityLog();
        a.setGroupId(groupId);
        a.setActorId(actorId);
        a.setAction(action);
        a.setEntityType(entityType);
        a.setEntityId(entityId);
        a.setDetails(details != null && details.length() > 1000 ? details.substring(0, 1000) : details);
        repo.save(a);
    }

    @Transactional(readOnly = true)
    public PageResponse<ActivityResponse> list(Long groupId, Long userId, Pageable pageable) {
        access.requireMember(groupId, userId);
        return PageResponse.from(repo.findByGroupId(groupId, pageable).map(ActivityResponse::from));
    }
}
