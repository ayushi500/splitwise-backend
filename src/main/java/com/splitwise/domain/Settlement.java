package com.splitwise.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "settlements")
@Getter @Setter @NoArgsConstructor
public class Settlement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long groupId;
    @Column(nullable = false) private Long payerId;
    @Column(nullable = false) private Long payeeId;
    @Column(nullable = false, precision = 19, scale = 2) private BigDecimal amount;
    private String note;
    @Column(nullable = false) private Long createdBy;
    @Column(nullable = false) private Instant createdAt = Instant.now();
}
