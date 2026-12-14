package com.splitwise.dto;

import com.splitwise.domain.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/** All request/response shapes in one place. */
public final class Dtos {
    private Dtos() {}

    // ---- auth ----
    public record RegisterRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 72) String password) {}

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}

    public record AuthResponse(String token, Long userId, String name, String email) {}

    // ---- groups ----
    public record GroupRequest(@NotBlank @Size(max = 100) String name, @Size(max = 500) String description) {}

    public record GroupResponse(Long id, String name, String description, Long createdBy, Instant createdAt, Role myRole) {}

    public record AddMemberRequest(@NotBlank @Email String email) {}

    public record RoleRequest(@NotNull Role role) {}

    public record MemberResponse(Long userId, String name, String email, Role role, Instant joinedAt) {}

    // ---- expenses ----
    /** value = exact amount for EXACT, percentage for PERCENTAGE, ignored for EQUAL. */
    public record SplitInput(@NotNull Long userId, BigDecimal value) {}

    public record ExpenseRequest(
            @NotBlank @Size(max = 255) String description,
            @NotNull @DecimalMin("0.01") @Digits(integer = 15, fraction = 2) BigDecimal amount,
            @NotNull Long paidBy,
            @NotNull SplitType splitType,
            @NotEmpty @Valid List<SplitInput> splits,
            Long version) {}   // optional: send the version you last read to get optimistic-lock protection on updates

    public record SplitResponse(Long userId, BigDecimal amount) {}

    public record ExpenseResponse(Long id, Long groupId, String description, BigDecimal amount, Long paidBy,
                                  SplitType splitType, Long createdBy, Instant createdAt, Instant updatedAt,
                                  Long version, List<SplitResponse> splits) {
        public static ExpenseResponse from(Expense e, List<ExpenseSplit> splits) {
            return new ExpenseResponse(e.getId(), e.getGroupId(), e.getDescription(), e.getAmount(), e.getPaidBy(),
                    e.getSplitType(), e.getCreatedBy(), e.getCreatedAt(), e.getUpdatedAt(), e.getVersion(),
                    splits.stream()
                            .sorted(Comparator.comparing(ExpenseSplit::getUserId))
                            .map(s -> new SplitResponse(s.getUserId(), s.getAmount()))
                            .toList());
        }
    }

    // ---- settlements ----
    public record SettlementRequest(
            @NotNull Long payerId,
            @NotNull Long payeeId,
            @NotNull @DecimalMin("0.01") @Digits(integer = 15, fraction = 2) BigDecimal amount,
            @Size(max = 255) String note) {}

    public record SettlementResponse(Long id, Long groupId, Long payerId, Long payeeId, BigDecimal amount,
                                     String note, Long createdBy, Instant createdAt) {
        public static SettlementResponse from(Settlement s) {
            return new SettlementResponse(s.getId(), s.getGroupId(), s.getPayerId(), s.getPayeeId(), s.getAmount(),
                    s.getNote(), s.getCreatedBy(), s.getCreatedAt());
        }
    }

    // ---- balances ----
    public record BalanceResponse(Long userId, String name, BigDecimal balance) {}

    public record TransferResponse(Long fromUserId, String fromName, Long toUserId, String toName, BigDecimal amount) {}

    public record MyGroupBalance(Long groupId, String groupName, BigDecimal balance) {}

    // ---- activity ----
    public record ActivityResponse(Long id, Long actorId, String action, String entityType, Long entityId,
                                   String details, Instant createdAt) {
        public static ActivityResponse from(ActivityLog a) {
            return new ActivityResponse(a.getId(), a.getActorId(), a.getAction(), a.getEntityType(), a.getEntityId(),
                    a.getDetails(), a.getCreatedAt());
        }
    }

    // ---- paging ----
    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
        public static <T> PageResponse<T> from(Page<T> p) {
            return new PageResponse<>(p.getContent(), p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
        }
    }
}
