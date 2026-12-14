package com.splitwise.repository;

import com.splitwise.domain.Settlement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SettlementRepository extends JpaRepository<Settlement, Long> {
    Page<Settlement> findByGroupId(Long groupId, Pageable pageable);

    @Query("select s from Settlement s where s.groupId = :gid and (s.payerId = :uid or s.payeeId = :uid)")
    Page<Settlement> findByGroupIdAndUser(@Param("gid") Long groupId, @Param("uid") Long userId, Pageable pageable);
}
