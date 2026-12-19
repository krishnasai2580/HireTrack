package com.hiretrack.entity;

import java.time.LocalDateTime;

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
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

@Entity
@Table(name = "student_email_otp_challenges", indexes = {
        @Index(name = "idx_student_email_otp_lookup",
                columnList = "student_profile_id, registered_email, created_at"),
        @Index(name = "idx_student_email_otp_expiry", columnList = "expires_at, consumed_at")
})
public class StudentEmailOtpChallenge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_profile_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_student_email_otp_challenges_student"))
    @JsonIgnore
    private StudentProfile studentProfile;

    @NotBlank
    @Email
    @Size(max = 254)
    @Column(name = "registered_email", nullable = false, length = 254)
    private String registeredEmail;

    @NotBlank
    @Size(min = 64, max = 64)
    @Pattern(regexp = "[0-9A-Fa-f]{64}")
    @Column(name = "otp_verifier", nullable = false, length = 64)
    @JsonIgnore
    private String otpVerifier;

    @NotNull
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @NotNull
    @PositiveOrZero
    @Column(name = "attempt_count", nullable = false)
    private Integer attemptCount = 0;

    @Column(name = "consumed_at")
    private LocalDateTime consumedAt;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected StudentEmailOtpChallenge() {
        // Required by JPA.
    }

    public StudentEmailOtpChallenge(StudentProfile studentProfile, String otpVerifier, LocalDateTime expiresAt) {
        this(studentProfile, otpVerifier, LocalDateTime.now(java.time.ZoneOffset.UTC), expiresAt);
    }

    public StudentEmailOtpChallenge(StudentProfile studentProfile, String otpVerifier,
            LocalDateTime createdAt, LocalDateTime expiresAt) {
        if (studentProfile == null || studentProfile.getUser() == null
                || studentProfile.getUser().getEmail() == null || studentProfile.getUser().getEmail().isBlank()) {
            throw new IllegalArgumentException("An OTP challenge must use the student's registered email.");
        }
        if (createdAt == null || expiresAt == null || !expiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException("An OTP challenge must expire after it is created.");
        }
        this.studentProfile = studentProfile;
        this.registeredEmail = studentProfile.getUser().getEmail();
        this.otpVerifier = otpVerifier;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
        this.attemptCount = 0;
    }

    public Long getId() { return id; }
    @JsonIgnore public StudentProfile getStudentProfile() { return studentProfile; }
    public String getRegisteredEmail() { return registeredEmail; }
    @JsonIgnore public String getOtpVerifier() { return otpVerifier; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public Integer getAttemptCount() { return attemptCount; }
    public LocalDateTime getConsumedAt() { return consumedAt; }
    public LocalDateTime getVerifiedAt() { return verifiedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    @AssertTrue(message = "OTP state must have a nonnegative attempt count, a later expiry, and consumed verification.")
    public boolean isStateConsistent() {
        return attemptCount != null && attemptCount >= 0
                && createdAt != null && expiresAt != null && expiresAt.isAfter(createdAt)
                && (verifiedAt == null || consumedAt != null);
    }

    public void recordFailedAttempt(LocalDateTime attemptedAt) {
        requireActiveAt(attemptedAt);
        if (attemptCount == null || attemptCount < 0 || attemptCount == Integer.MAX_VALUE) {
            throw new IllegalStateException("The OTP attempt count is invalid.");
        }
        attemptCount++;
    }

    public void markVerified(LocalDateTime verifiedAt) {
        requireActiveAt(verifiedAt);
        if (verifiedAt == null) throw new IllegalArgumentException("Verification time is required.");
        this.consumedAt = verifiedAt;
        this.verifiedAt = verifiedAt;
    }

    public void invalidate(LocalDateTime invalidatedAt) {
        if (invalidatedAt == null) throw new IllegalArgumentException("Invalidation time is required.");
        if (consumedAt == null) this.consumedAt = invalidatedAt;
    }

    private void requireActiveAt(LocalDateTime time) {
        if (time == null || consumedAt != null || verifiedAt != null || !time.isBefore(expiresAt)) {
            throw new IllegalStateException("The OTP challenge is expired or has already been consumed.");
        }
    }
}
