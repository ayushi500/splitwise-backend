package com.splitwise.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "expenses")
@Getter @Setter @NoArgsConstructor
public class Expense {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long groupId;
    @Column(nullable = false) private String description;
    @Column(nullable = false, precision = 19, scale = 2) private BigDecimal amount;
    @Column(nullable = false) private Long paidBy;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private SplitType splitType;
    @Column(nullable = false) private Long createdBy;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    @Column(nullable = false) private Instant updatedAt = Instant.now();
    @Column(nullable = false) private boolean deleted = false;
    /** Optimistic locking: concurrent edits of the same expense fail with 409 instead of overwriting. */
    @Version private Long version;
}
