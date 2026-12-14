package com.splitwise.repository;

import com.splitwise.domain.Expense;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ExpenseRepository extends JpaRepository<Expense, Long>, JpaSpecificationExecutor<Expense> {
    Optional<Expense> findByIdAndGroupIdAndDeletedFalse(Long id, Long groupId);

    @Query("select e from Expense e where e.deleted = false and (e.paidBy = :uid or exists "
            + "(select 1 from ExpenseSplit s where s.expenseId = e.id and s.userId = :uid))")
    Page<Expense> findInvolving(@Param("uid") Long userId, Pageable pageable);
}
