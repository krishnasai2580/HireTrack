package com.hiretrack.entity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.time.LocalDate;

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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(
        name = "companies",
        indexes = {
                @Index(name = "idx_companies_name", columnList = "company_name"),
                @Index(name = "idx_companies_verification", columnList = "verification_status")
        },
        uniqueConstraints = {
                @jakarta.persistence.UniqueConstraint(name = "uq_companies_cin_llpin", columnNames = "cin_llpin"),
                @jakarta.persistence.UniqueConstraint(name = "uq_companies_gstin", columnNames = "gstin")
        })
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @NotBlank
    @Size(max = 180)
    @Column(name = "company_name", nullable = false, length = 180)
    private String companyName;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Size(max = 2048)
    @Column(name = "website", length = 2048)
    private String website;

    @Size(max = 120)
    @Column(name = "industry", length = 120)
    private String industry;

    @Size(max = 180)
    @Column(name = "location", length = 180)
    private String location;

    @Size(max = 200)
    @Column(name = "legal_name", length = 200)
    private String legalName;

    @Enumerated(EnumType.STRING)
    @Column(name = "legal_form", length = 24)
    private CompanyLegalForm legalForm;

    @Size(max = 21)
    @Column(name = "cin_llpin", length = 21)
    private String cinLlpin;

    @Size(max = 15)
    @Column(name = "gstin", length = 15)
    private String gstin;

    @jakarta.validation.constraints.Email
    @Size(max = 254)
    @Column(name = "official_business_email", length = 254)
    private String officialBusinessEmail;

    @Column(name = "registered_address", columnDefinition = "TEXT")
    private String registeredAddress;

    @Column(name = "incorporation_date")
    private LocalDate incorporationDate;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 8)
    private VerificationStatus verificationStatus = VerificationStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by", foreignKey = @ForeignKey(name = "fk_companies_reviewer"))
    @JsonIgnore
    private User reviewer;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "review_reason", length = 2000)
    private String reviewReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @JsonIgnore
    @OneToMany(mappedBy = "company", fetch = FetchType.LAZY)
    private List<RecruiterProfile> recruiters = new ArrayList<>();

    @JsonIgnore
    @OneToMany(mappedBy = "company", fetch = FetchType.LAZY)
    private List<Job> jobs = new ArrayList<>();

    protected Company() {
        // Required by JPA.
    }

    public Company(String companyName) {
        this.companyName = companyName;
        this.verificationStatus = VerificationStatus.PENDING;
    }

    public Long getId() {
        return id;
    }

    public String getCompanyName() {
        return companyName;
    }

    public String getDescription() {
        return description;
    }

    public String getWebsite() {
        return website;
    }

    public String getIndustry() {
        return industry;
    }

    public String getLocation() {
        return location;
    }

    public String getLegalName() { return legalName; }
    public CompanyLegalForm getLegalForm() { return legalForm; }
    public String getCinLlpin() { return cinLlpin; }
    public String getGstin() { return gstin; }
    public String getOfficialBusinessEmail() { return officialBusinessEmail; }
    public String getRegisteredAddress() { return registeredAddress; }
    public LocalDate getIncorporationDate() { return incorporationDate; }
    @JsonIgnore public User getReviewer() { return reviewer; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public String getReviewReason() { return reviewReason; }

    public VerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    @JsonIgnore
    public List<RecruiterProfile> getRecruiters() {
        return List.copyOf(recruiters);
    }

    @JsonIgnore
    public List<Job> getJobs() {
        return List.copyOf(jobs);
    }

    public void updateDetails(String description, String website, String industry, String location) {
        this.description = description;
        this.website = website;
        this.industry = industry;
        this.location = location;
    }

    public void changeVerificationStatus(VerificationStatus verificationStatus) {
        this.verificationStatus = verificationStatus;
    }

    public void updateLegalDetails(String legalName, CompanyLegalForm legalForm, String cinLlpin, String gstin,
            String officialBusinessEmail, String registeredAddress, LocalDate incorporationDate) {
        this.legalName = legalName;
        this.legalForm = legalForm;
        this.cinLlpin = cinLlpin;
        this.gstin = gstin;
        this.officialBusinessEmail = officialBusinessEmail;
        this.registeredAddress = registeredAddress;
        this.incorporationDate = incorporationDate;
    }

    public void recordVerificationDecision(VerificationStatus status, User reviewer,
            LocalDateTime reviewedAt, String reason) {
        if (verificationStatus != VerificationStatus.PENDING) {
            throw new IllegalStateException("Only pending companies can be reviewed.");
        }
        if (status != VerificationStatus.VERIFIED && status != VerificationStatus.REJECTED) {
            throw new IllegalArgumentException("A company decision must be VERIFIED or REJECTED.");
        }
        if (reviewer == null || reviewer.getRole() != UserRole.ADMIN || reviewedAt == null) {
            throw new IllegalArgumentException("A verification decision requires an administrator and review time.");
        }
        if (status == VerificationStatus.REJECTED && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A reason is required to reject a company.");
        }
        this.verificationStatus = status;
        this.reviewer = reviewer;
        this.reviewedAt = reviewedAt;
        this.reviewReason = reason == null || reason.isBlank() ? null : reason.trim();
    }
}
