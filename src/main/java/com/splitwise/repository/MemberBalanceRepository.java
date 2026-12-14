package com.splitwise.repository;

import com.splitwise.domain.MemberBalance;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MemberBalanceRepository extends JpaRepository<MemberBalance, Long> {
    List<MemberBalance> findByGroupId(Long groupId);
    List<MemberBalance> findByUserId(Long userId);
    Optional<MemberBalance> findByGroupIdAndUserId(Long groupId, Long userId);

    /** SELECT ... FOR UPDATE, always in userId order so concurrent writers cannot deadlock each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from MemberBalance b where b.groupId = :gid and b.userId in :ids order by b.userId")
    List<MemberBalance> lockAll(@Param("gid") Long groupId, @Param("ids") Collection<Long> userIds);
}
