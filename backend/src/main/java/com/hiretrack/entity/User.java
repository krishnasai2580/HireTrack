package com.hiretrack.entity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity(name = "HireTrackUser")
@Table(
        name = "users",
        uniqueConstraints = @UniqueConstraint(name = "uq_users_email", columnNames = "email"),
        indexes = {
                @Index(name = "idx_users_role_status", columnList = "role, account_status"),
                @Index(name = "idx_users_temporary_password_request", columnList = "temporary_password_request_id")
        })
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @NotBlank
    @Size(max = 160)
    @Column(name = "full_name", nullable = false, length = 160)
    private String fullName;

    @NotBlank
    @Email
    @Size(max = 254)
    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @NotBlank
    @Size(max = 255)
    @JsonIgnore
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Size(max = 30)
    @Column(name = "phone", length = 30)
    private String phone;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 9)
    private UserRole role;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 9)
    private AccountStatus accountStatus = AccountStatus.ACTIVE;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    @Column(name = "temporary_password_expires_at")
    private LocalDateTime temporaryPasswordExpiresAt;

    @Column(name = "temporary_password_request_id")
    private Long temporaryPasswordRequestId;

    @Column(name = "auth_version", nullable = false)
    private Long authVersion = 0L;

    @jakarta.persistence.ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @jakarta.persistence.JoinColumn(name = "temporary_password_request_id", insertable = false, updatable = false,
            foreignKey = @jakarta.persistence.ForeignKey(name = "fk_users_temporary_password_request"))
    @JsonIgnore
    private AdminPasswordResetRequest temporaryPasswordRequest;

    @JsonIgnore
    @OneToOne(mappedBy = "user", fetch = FetchType.LAZY)
    private StudentProfile studentProfile;

    @JsonIgnore
    @OneToOne(mappedBy = "user", fetch = FetchType.LAZY)
    private RecruiterProfile recruiterProfile;

    @JsonIgnore
    @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
    private List<Notification> notifications = new ArrayList<>();

    protected User() {
        // Required by JPA.
    }

    public User(String fullName, String email, String passwordHash, UserRole role) {
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.accountStatus = AccountStatus.ACTIVE;
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    @JsonIgnore
    public String getPasswordHash() {
        return passwordHash;
    }

    public String getPhone() {
        return phone;
    }

    public UserRole getRole() {
        return role;
    }

    public AccountStatus getAccountStatus() {
        return accountStatus;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public boolean mustChangePassword() { return mustChangePassword; }
    public LocalDateTime getTemporaryPasswordExpiresAt() { return temporaryPasswordExpiresAt; }
    public Long getTemporaryPasswordRequestId() { return temporaryPasswordRequestId; }
    public Long getAuthVersion() { return authVersion == null ? 0L : authVersion; }

    @JsonIgnore
    public StudentProfile getStudentProfile() {
        return studentProfile;
    }

    @JsonIgnore
    public RecruiterProfile getRecruiterProfile() {
        return recruiterProfile;
    }

    @JsonIgnore
    public List<Notification> getNotifications() {
        return List.copyOf(notifications);
    }

    public void updateContact(String fullName, String phone) {
        this.fullName = fullName;
        this.phone = phone;
    }

    public void changeAccountStatus(AccountStatus accountStatus) {
        this.accountStatus = accountStatus;
    }

    /** Replaces only the stored one-way password hash. Callers must encode raw passwords first. */
    public void replacePasswordHash(String passwordHash) {
        if (passwordHash == null || passwordHash.isBlank() || passwordHash.length() > 255) {
            throw new IllegalArgumentException("A valid encoded password hash is required.");
        }
        this.passwordHash = passwordHash;
    }

    public void issueTemporaryPassword(String passwordHash, LocalDateTime expiresAt, Long requestId) {
        if (passwordHash == null || passwordHash.isBlank() || passwordHash.length() > 255
                || expiresAt == null || requestId == null) {
            throw new IllegalArgumentException("A valid temporary password state is required.");
        }
        this.passwordHash = passwordHash;
        this.mustChangePassword = true;
        this.temporaryPasswordExpiresAt = expiresAt;
        this.temporaryPasswordRequestId = requestId;
        this.authVersion = getAuthVersion() + 1;
    }

    public void completeTemporaryPasswordChange(String passwordHash) {
        if (!mustChangePassword || temporaryPasswordRequestId == null) {
            throw new IllegalStateException("No temporary password change is pending.");
        }
        replacePasswordHash(passwordHash);
        mustChangePassword = false;
        temporaryPasswordExpiresAt = null;
        temporaryPasswordRequestId = null;
        authVersion = getAuthVersion() + 1;
    }

    /** Applies the specific, controlled STUDENT-to-RECRUITER onboarding transition. */
    public void promoteToRecruiter() {
        if (role != UserRole.STUDENT || accountStatus != AccountStatus.ACTIVE) {
            throw new IllegalStateException("Only active student accounts can be onboarded as recruiters.");
        }
        this.role = UserRole.RECRUITER;
    }
}
