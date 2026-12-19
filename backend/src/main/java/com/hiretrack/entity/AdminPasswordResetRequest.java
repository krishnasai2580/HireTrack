package com.hiretrack.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "password_reset_requests", indexes = {
        @Index(name = "idx_password_reset_requests_user_requested", columnList = "user_id, requested_at"),
        @Index(name = "idx_password_reset_requests_status_requested", columnList = "status, requested_at"),
        @Index(name = "idx_password_reset_requests_reviewer", columnList = "reviewed_by, reviewed_at")
})
public class AdminPasswordResetRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_password_reset_requests_user"))
    private User user;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private PasswordResetRequestStatus status = PasswordResetRequestStatus.PENDING;

    @CreationTimestamp
    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by", foreignKey = @ForeignKey(name = "fk_password_reset_requests_reviewer"))
    private User reviewer;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Size(max = 1000)
    @Column(name = "review_reason", length = 1000)
    private String reviewReason;

    @Column(name = "temporary_credential_expires_at")
    private LocalDateTime temporaryCredentialExpiresAt;

    @Column(name = "temporary_credential_consumed_at")
    private LocalDateTime temporaryCredentialConsumedAt;

    @Column(name = "temporary_credential_invalidated_at")
    private LocalDateTime temporaryCredentialInvalidatedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    protected AdminPasswordResetRequest() { }

    public AdminPasswordResetRequest(User user) {
        if (user == null) throw new IllegalArgumentException("A password reset request requires an account.");
        this.user = user;
        this.status = PasswordResetRequestStatus.PENDING;
    }

    public void reject(User admin, String reason, LocalDateTime at) {
        requirePending();
        if (admin == null || admin.getRole() != UserRole.ADMIN || reason == null || reason.isBlank()
                || reason.trim().length() > 1000 || at == null) {
            throw new IllegalArgumentException("A valid administrator, rejection reason and review time are required.");
        }
        reviewer = admin;
        reviewedAt = at;
        reviewReason = reason.trim();
        status = PasswordResetRequestStatus.REJECTED;
    }

    public void complete(LocalDateTime at) {
        if (status != PasswordResetRequestStatus.APPROVED || temporaryCredentialExpiresAt == null
                || temporaryCredentialConsumedAt != null || temporaryCredentialInvalidatedAt != null || at == null) {
            throw new IllegalStateException("Only an approved request can be completed.");
        }
        temporaryCredentialConsumedAt = at;
        status = PasswordResetRequestStatus.COMPLETED;
        completedAt = at;
    }

    public void approveWithTemporaryCredential(User admin, LocalDateTime expiry, LocalDateTime at) {
        requirePending();
        if (admin == null || admin.getRole() != UserRole.ADMIN || expiry == null || at == null || !expiry.isAfter(at)) {
            throw new IllegalArgumentException("A valid administrator and temporary credential expiry are required.");
        }
        reviewer = admin;
        reviewedAt = at;
        reviewReason = null;
        temporaryCredentialExpiresAt = expiry;
        temporaryCredentialConsumedAt = null;
        temporaryCredentialInvalidatedAt = null;
        status = PasswordResetRequestStatus.APPROVED;
    }

    public void invalidateTemporaryCredential(LocalDateTime at) {
        if (status == PasswordResetRequestStatus.APPROVED && temporaryCredentialConsumedAt == null
                && temporaryCredentialInvalidatedAt == null) {
            if (at == null) throw new IllegalArgumentException("Invalidation time is required.");
            temporaryCredentialInvalidatedAt = at;
        }
    }

    private void requirePending() {
        if (status != PasswordResetRequestStatus.PENDING) {
            throw new IllegalStateException("Only pending password reset requests can be reviewed.");
        }
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public PasswordResetRequestStatus getStatus() { return status; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public User getReviewer() { return reviewer; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public String getReviewReason() { return reviewReason; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public LocalDateTime getTemporaryCredentialExpiresAt() { return temporaryCredentialExpiresAt; }
    public LocalDateTime getTemporaryCredentialConsumedAt() { return temporaryCredentialConsumedAt; }
    public LocalDateTime getTemporaryCredentialInvalidatedAt() { return temporaryCredentialInvalidatedAt; }
}
