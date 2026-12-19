package com.hiretrack.entity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "student_verification_requests", indexes = {
        @Index(name = "idx_student_verification_status_submitted", columnList = "status, submitted_at"),
        @Index(name = "idx_student_verification_student_submitted", columnList = "student_profile_id, submitted_at, id"),
        @Index(name = "idx_student_verification_reviewer", columnList = "reviewed_by"),
        @Index(name = "uq_student_verification_one_pending", columnList = "pending_student_profile_id", unique = true)
})
public class StudentVerificationRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_profile_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_student_verification_requests_student"))
    @JsonIgnore
    private StudentProfile studentProfile;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "profile_category", nullable = false, length = 20)
    private ProfileCategory profileCategory;

    @Column(name = "pending_student_profile_id", insertable = false, updatable = false)
    private Long pendingStudentProfileId;

    @NotBlank
    @Size(max = 200)
    @Column(name = "institution_name", nullable = false, length = 200)
    private String institutionName;

    @NotBlank
    @Email
    @Size(max = 254)
    @Column(name = "verified_personal_email", nullable = false, length = 254)
    private String verifiedPersonalEmail;

    @NotBlank
    @Size(max = 64)
    @Column(name = "submitted_registration_number", nullable = false, length = 64)
    private String submittedRegistrationNumber;

    @NotBlank
    @Size(max = 120)
    @Column(name = "submitted_department", nullable = false, length = 120)
    private String submittedDepartment;

    @NotNull
    @Positive
    @Column(name = "submitted_graduation_year", nullable = false)
    private Integer submittedGraduationYear;

    @NotNull
    @Column(name = "email_verified_at", nullable = false)
    private LocalDateTime emailVerifiedAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 18)
    private StudentVerificationStatus status = StudentVerificationStatus.PENDING;

    @CreationTimestamp
    @Column(name = "submitted_at", nullable = false, updatable = false)
    private LocalDateTime submittedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by", foreignKey = @ForeignKey(name = "fk_student_verification_requests_reviewer"))
    @JsonIgnore
    private User reviewer;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "review_reason", columnDefinition = "TEXT")
    private String reviewReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @JsonIgnore
    @OneToMany(mappedBy = "verificationRequest", cascade = CascadeType.PERSIST, fetch = FetchType.LAZY)
    private List<StudentVerificationDocument> documents = new ArrayList<>();

    protected StudentVerificationRequest() {
        // Required by JPA.
    }

    public StudentVerificationRequest(StudentProfile studentProfile, ProfileCategory profileCategory,
            String institutionName, String verifiedPersonalEmail,
            String submittedRegistrationNumber, String submittedDepartment, Integer submittedGraduationYear,
            LocalDateTime emailVerifiedAt, List<StudentVerificationDocument> submittedDocuments) {
        if (studentProfile == null || studentProfile.getUser() == null || verifiedPersonalEmail == null
                || studentProfile.getUser().getEmail() == null
                || !studentProfile.getUser().getEmail().equalsIgnoreCase(verifiedPersonalEmail.trim())) {
            throw new IllegalArgumentException("Verification must use the authenticated student's registered email.");
        }
        validateDocuments(profileCategory, submittedDocuments);
        this.studentProfile = studentProfile;
        this.profileCategory = profileCategory;
        if (studentProfile != null) studentProfile.changeProfileCategory(profileCategory);
        this.institutionName = institutionName;
        this.verifiedPersonalEmail = verifiedPersonalEmail.trim();
        this.submittedRegistrationNumber = submittedRegistrationNumber;
        this.submittedDepartment = submittedDepartment;
        this.submittedGraduationYear = submittedGraduationYear;
        this.emailVerifiedAt = emailVerifiedAt;
        this.status = StudentVerificationStatus.PENDING;
        submittedDocuments.forEach(this::addDocument);
    }

    private static void validateDocuments(ProfileCategory category, List<StudentVerificationDocument> submittedDocuments) {
        if (category == null || submittedDocuments == null || submittedDocuments.isEmpty()) {
            throw new IllegalArgumentException("A profile category and its required educational documents are required.");
        }
        Set<VerificationDocumentType> types = new HashSet<>();
        for (StudentVerificationDocument document : submittedDocuments) {
            if (document == null || !types.add(document.getDocumentType())) {
                throw new IllegalArgumentException("A document is missing or a document type was submitted more than once.");
            }
        }
        if (category == ProfileCategory.CURRENT_STUDENT
                && (types.size() != 1 || !types.contains(VerificationDocumentType.COLLEGE_ID))) {
            throw new IllegalArgumentException("Current students must submit one college ID and no graduate documents.");
        }
        if (category == ProfileCategory.GRADUATE_JOB_SEEKER
                && (types.contains(VerificationDocumentType.COLLEGE_ID)
                        || types.stream().noneMatch(StudentVerificationRequest::isGraduateDocument))) {
            throw new IllegalArgumentException("Graduate job seekers must submit at least one graduation document.");
        }
    }

    private static boolean isGraduateDocument(VerificationDocumentType type) {
        return type == VerificationDocumentType.DEGREE_CERTIFICATE
                || type == VerificationDocumentType.PROVISIONAL_CERTIFICATE
                || type == VerificationDocumentType.FINAL_MARKSHEET;
    }

    private void addDocument(StudentVerificationDocument document) {
        document.attachTo(this);
        documents.add(document);
    }

    public Long getId() { return id; }
    @JsonIgnore public StudentProfile getStudentProfile() { return studentProfile; }
    public ProfileCategory getProfileCategory() { return profileCategory; }
    public Long getPendingStudentProfileId() { return pendingStudentProfileId; }
    public String getInstitutionName() { return institutionName; }
    public String getVerifiedPersonalEmail() { return verifiedPersonalEmail; }
    public String getSubmittedRegistrationNumber() { return submittedRegistrationNumber; }
    public String getSubmittedDepartment() { return submittedDepartment; }
    public Integer getSubmittedGraduationYear() { return submittedGraduationYear; }
    public LocalDateTime getEmailVerifiedAt() { return emailVerifiedAt; }
    public StudentVerificationStatus getStatus() { return status; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    @JsonIgnore public User getReviewer() { return reviewer; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public String getReviewReason() { return reviewReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    @JsonIgnore public List<StudentVerificationDocument> getDocuments() { return List.copyOf(documents); }

    public boolean hasValidCategoryDocuments() {
        try {
            validateDocuments(profileCategory, documents);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public void recordReview(User reviewer, StudentVerificationStatus decision, LocalDateTime reviewedAt, String reason) {
        if (status != StudentVerificationStatus.PENDING) {
            throw new IllegalStateException("Only pending verification requests can be reviewed.");
        }
        if (reviewer == null || reviewer.getRole() != UserRole.ADMIN) {
            throw new IllegalArgumentException("A verification reviewer must be an admin user.");
        }
        if (decision == null || decision == StudentVerificationStatus.PENDING) {
            throw new IllegalArgumentException("A review must set a final or resubmission status.");
        }
        if ((decision == StudentVerificationStatus.REJECTED || decision == StudentVerificationStatus.NEEDS_RESUBMISSION)
                && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A reason is required for rejection or resubmission.");
        }
        if (reviewedAt == null) throw new IllegalArgumentException("Review time is required.");
        this.status = decision;
        this.reviewer = reviewer;
        this.reviewedAt = reviewedAt;
        this.reviewReason = reason == null || reason.isBlank() ? null : reason.trim();
        if (!isReviewStateConsistent()) {
            throw new IllegalStateException("The resulting verification review state is inconsistent.");
        }
    }

    @AssertTrue(message = "Verification status, reviewer, review time, and reason must be consistent.")
    public boolean isReviewStateConsistent() {
        if (status == null) return false;
        if (status == StudentVerificationStatus.PENDING) {
            return reviewer == null && reviewedAt == null && (reviewReason == null || reviewReason.isBlank());
        }
        if (reviewer == null || reviewer.getRole() != UserRole.ADMIN || reviewedAt == null) return false;
        return (status != StudentVerificationStatus.REJECTED
                    && status != StudentVerificationStatus.NEEDS_RESUBMISSION)
                || (reviewReason != null && !reviewReason.isBlank());
    }
}
