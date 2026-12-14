package com.splitwise.repository;

import com.splitwise.domain.ExpenseSplit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ExpenseSplitRepository extends JpaRepository<ExpenseSplit, Long> {
    List<ExpenseSplit> findByExpenseId(Long expenseId);
    List<ExpenseSplit> findByExpenseIdIn(Collection<Long> expenseIds);

    @Modifying
    @Query("delete from ExpenseSplit s where s.expenseId = :id")
    void deleteByExpenseId(@Param("id") Long expenseId);
}
