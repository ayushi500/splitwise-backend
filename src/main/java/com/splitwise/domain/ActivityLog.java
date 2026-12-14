package com.splitwise.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "activity_log")
@Getter @Setter @NoArgsConstructor
public class ActivityLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long groupId;
    @Column(nullable = false) private Long actorId;
    @Column(nullable = false) private String action;
    @Column(nullable = false) private String entityType;
    private Long entityId;
    private String details;
    @Column(nullable = false) private Instant createdAt = Instant.now();
}
