package com.splitwise.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "expense_splits")
@Getter @Setter @NoArgsConstructor
public class ExpenseSplit {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long expenseId;
    @Column(nullable = false) private Long userId;
    @Column(nullable = false, precision = 19, scale = 2) private BigDecimal amount;
}
