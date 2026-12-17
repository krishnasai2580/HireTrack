package com.hiretrack.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Entity
@Table(
        name = "student_profiles",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_student_profiles_user", columnNames = "user_id"),
                @UniqueConstraint(name = "uq_student_profiles_registration", columnNames = "registration_number")
        },
        indexes = @Index(name = "idx_student_profiles_department_year", columnList = "department, graduation_year"))
public class StudentProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            unique = true,
            foreignKey = @ForeignKey(name = "fk_student_profiles_user"))
    @JsonIgnore
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "profile_category", length = 20)
    private ProfileCategory profileCategory;

    @Column(name = "profile_category_changed_at")
    private LocalDateTime profileCategoryChangedAt;

    @Size(max = 64)
    @Column(name = "registration_number", length = 64)
    private String registrationNumber;

    @Size(max = 120)
    @Column(name = "department", length = 120)
    private String department;

    @Positive
    @Column(name = "graduation_year")
    private Integer graduationYear;

    @DecimalMin("0.00")
    @Digits(integer = 3, fraction = 2)
    @Column(name = "cgpa", precision = 5, scale = 2)
    private BigDecimal cgpa;

    @Size(max = 2048)
    @Column(name = "resume_url", length = 2048)
    private String resumeUrl;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Size(max = 36)
    @Column(name = "resume_storage_key", length = 36, unique = true)
    private String resumeStorageKey;

    @Size(max = 255)
    @Column(name = "resume_original_filename", length = 255)
    private String resumeOriginalFilename;

    @Size(max = 100)
    @Column(name = "resume_content_type", length = 100)
    private String resumeContentType;

    @jakarta.validation.constraints.Positive
    @Column(name = "resume_file_size")
    private Long resumeFileSize;

    @Size(min = 64, max = 64)
    @jakarta.validation.constraints.Pattern(regexp = "[0-9A-Fa-f]{64}")
    @Column(name = "resume_checksum", length = 64)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String resumeChecksum;

    @Column(name = "bio", columnDefinition = "TEXT")
    private String bio;

    @JsonIgnore
    @OneToMany(mappedBy = "student", fetch = FetchType.LAZY)
    private List<Application> applications = new ArrayList<>();

    protected StudentProfile() {
        // Required by JPA.
    }

    public StudentProfile(User user) {
        this.user = user;
    }

    public Long getId() {
        return id;
    }

    @JsonIgnore
    public User getUser() {
        return user;
    }

    public ProfileCategory getProfileCategory() {
        return profileCategory;
    }

    public LocalDateTime getProfileCategoryChangedAt() { return profileCategoryChangedAt; }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public String getDepartment() {
        return department;
    }

    public Integer getGraduationYear() {
        return graduationYear;
    }

    public BigDecimal getCgpa() {
        return cgpa;
    }

    public String getResumeUrl() {
        return resumeUrl;
    }

    @JsonIgnore public String getResumeStorageKey() { return resumeStorageKey; }
    public String getResumeOriginalFilename() { return resumeOriginalFilename; }
    public String getResumeContentType() { return resumeContentType; }
    public Long getResumeFileSize() { return resumeFileSize; }
    @JsonIgnore public String getResumeChecksum() { return resumeChecksum; }

    public void replaceResume(String storageKey, String originalFilename, String contentType, Long fileSize, String checksum) {
        this.resumeStorageKey = storageKey;
        this.resumeOriginalFilename = originalFilename;
        this.resumeContentType = contentType;
        this.resumeFileSize = fileSize;
        this.resumeChecksum = checksum;
    }

    public String getBio() {
        return bio;
    }

    public void changeProfileCategory(ProfileCategory profileCategory) {
        if (profileCategory == null) throw new IllegalArgumentException("A profile category is required.");
        if (this.profileCategory != profileCategory) {
            this.profileCategory = profileCategory;
            this.profileCategoryChangedAt = LocalDateTime.now(ZoneOffset.UTC);
        }
    }

    @JsonIgnore
    public List<Application> getApplications() {
        return List.copyOf(applications);
    }

    public void updateProfile(
            String registrationNumber,
            String department,
            Integer graduationYear,
            BigDecimal cgpa,
            String resumeUrl,
            String bio) {
        this.registrationNumber = registrationNumber;
        this.department = department;
        this.graduationYear = graduationYear;
        this.cgpa = cgpa;
        this.resumeUrl = resumeUrl;
        this.bio = bio;
    }
}
