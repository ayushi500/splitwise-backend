package com.splitwise.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Running net balance of one member in one group. Positive = is owed, negative = owes. */
@Entity
@Table(name = "member_balances")
@Getter @Setter @NoArgsConstructor
public class MemberBalance {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long groupId;
    @Column(nullable = false) private Long userId;
    @Column(nullable = false, precision = 19, scale = 2) private BigDecimal balance = BigDecimal.ZERO.setScale(2);
    @Version private Long version;
}
