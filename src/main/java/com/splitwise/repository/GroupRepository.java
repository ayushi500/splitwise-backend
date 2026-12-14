package com.splitwise.repository;

import com.splitwise.domain.ExpenseGroup;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GroupRepository extends JpaRepository<ExpenseGroup, Long> {
    @Query("select g from ExpenseGroup g where g.id in (select m.groupId from GroupMember m where m.userId = :uid)")
    Page<ExpenseGroup> findForUser(@Param("uid") Long userId, Pageable pageable);
}
