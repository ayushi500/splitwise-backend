package com.splitwise.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "idempotency_keys")
@Getter @Setter @NoArgsConstructor
public class IdempotencyKey {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long userId;
    @Column(name = "idem_key", nullable = false) private String idemKey;
    @Column(nullable = false) private Long groupId;
    @Column(nullable = false) private Long expenseId;
    @Column(nullable = false) private String requestHash;
    @Column(nullable = false) private Instant createdAt = Instant.now();
}
