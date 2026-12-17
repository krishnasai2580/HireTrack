package com.hiretrack.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(
        name = "jobs",
        indexes = {
                @Index(name = "idx_jobs_company_status", columnList = "company_id, job_status"),
                @Index(name = "idx_jobs_status_deadline", columnList = "job_status, application_deadline"),
                @Index(name = "idx_jobs_graduation_year", columnList = "graduation_year")
        })
public class Job {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false, foreignKey = @ForeignKey(name = "fk_jobs_company"))
    @JsonIgnore
    private Company company;

    @NotBlank
    @Size(max = 200)
    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @NotBlank
    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Size(max = 180)
    @Column(name = "location", length = 180)
    private String location;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, length = 12)
    private EmploymentType employmentType;

    @DecimalMin("0.00")
    @Digits(integer = 3, fraction = 2)
    @Column(name = "minimum_cgpa", precision = 5, scale = 2)
    private BigDecimal minimumCgpa;

    @Positive
    @Column(name = "graduation_year")
    private Integer graduationYear;

    @Column(name = "application_deadline")
    private LocalDateTime applicationDeadline;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "job_status", nullable = false, length = 9)
    private JobStatus jobStatus = JobStatus.DRAFT;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @JsonIgnore
    @OneToMany(mappedBy = "job", fetch = FetchType.LAZY)
    private List<JobSkill> skills = new ArrayList<>();

    @JsonIgnore
    @OneToMany(mappedBy = "job", fetch = FetchType.LAZY)
    private List<Application> applications = new ArrayList<>();

    protected Job() {
        // Required by JPA.
    }

    public Job(Company company, String title, String description, EmploymentType employmentType) {
        this.company = company;
        this.title = title;
        this.description = description;
        this.employmentType = employmentType;
        this.jobStatus = JobStatus.DRAFT;
    }

    public Long getId() {
        return id;
    }

    @JsonIgnore
    public Company getCompany() {
        return company;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getLocation() {
        return location;
    }

    public EmploymentType getEmploymentType() {
        return employmentType;
    }

    public BigDecimal getMinimumCgpa() {
        return minimumCgpa;
    }

    public Integer getGraduationYear() {
        return graduationYear;
    }

    public LocalDateTime getApplicationDeadline() {
        return applicationDeadline;
    }

    public JobStatus getJobStatus() {
        return jobStatus;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    @JsonIgnore
    public List<JobSkill> getSkills() {
        return List.copyOf(skills);
    }

    @JsonIgnore
    public List<Application> getApplications() {
        return List.copyOf(applications);
    }

    public void updateDetails(
            String title,
            String description,
            String location,
            EmploymentType employmentType,
            BigDecimal minimumCgpa,
            Integer graduationYear,
            LocalDateTime applicationDeadline) {
        this.title = title;
        this.description = description;
        this.location = location;
        this.employmentType = employmentType;
        this.minimumCgpa = minimumCgpa;
        this.graduationYear = graduationYear;
        this.applicationDeadline = applicationDeadline;
    }

    public void changeStatus(JobStatus jobStatus) {
        this.jobStatus = jobStatus;
    }
}