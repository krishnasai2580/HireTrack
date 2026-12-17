package com.hiretrack.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "password_reset_tokens", uniqueConstraints =
        @UniqueConstraint(name = "uq_password_reset_token_hash", columnNames = "token_hash"), indexes = {
        @Index(name = "idx_password_reset_user_created", columnList = "user_id, created_at"),
        @Index(name = "idx_password_reset_expiry", columnList = "expires_at, consumed_at")
})
public class PasswordResetToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_password_reset_tokens_user"))
    @JsonIgnore
    private User user;

    @NotNull @Size(min = 64, max = 64) @Pattern(regexp = "[0-9a-f]{64}")
    @Column(name = "token_hash", nullable = false, length = 64)
    @JsonIgnore
    private String tokenHash;

    @NotNull
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @NotNull @PositiveOrZero
    @Column(name = "attempt_count", nullable = false)
    private Integer attemptCount = 0;

    @Column(name = "consumed_at")
    private LocalDateTime consumedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected PasswordResetToken() { }

    public PasswordResetToken(User user, String tokenHash, LocalDateTime expiresAt) {
        if (user == null || tokenHash == null || expiresAt == null) throw new IllegalArgumentException("A reset token requires an account, hash and expiry.");
        this.user = user;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.attemptCount = 0;
    }

    public Long getId() { return id; }
    @JsonIgnore public User getUser() { return user; }
    @JsonIgnore public String getTokenHash() { return tokenHash; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public Integer getAttemptCount() { return attemptCount; }
    public LocalDateTime getConsumedAt() { return consumedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void recordAttempt() { attemptCount++; }
    public void consume(LocalDateTime at) {
        if (at == null) throw new IllegalArgumentException("Consumption time is required.");
        if (consumedAt != null) throw new IllegalStateException("Reset token has already been consumed.");
        consumedAt = at;
    }
}
