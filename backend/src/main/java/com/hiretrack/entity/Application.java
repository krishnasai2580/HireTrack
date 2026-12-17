package com.hiretrack.entity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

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
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(
        name = "applications",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_applications_student_job",
                columnNames = {"student_id", "job_id"}),
        indexes = {
                @Index(name = "idx_applications_job_status", columnList = "job_id, application_status"),
                @Index(name = "idx_applications_student_applied", columnList = "student_id, applied_at")
        })
public class Application {

    private static final Map<ApplicationStatus, EnumSet<ApplicationStatus>> ALLOWED_STATUS_TRANSITIONS = Map.of(
            ApplicationStatus.APPLIED, EnumSet.of(ApplicationStatus.UNDER_REVIEW, ApplicationStatus.REJECTED),
            ApplicationStatus.UNDER_REVIEW, EnumSet.of(ApplicationStatus.SHORTLISTED, ApplicationStatus.REJECTED),
            ApplicationStatus.SHORTLISTED, EnumSet.of(ApplicationStatus.INTERVIEW_SCHEDULED, ApplicationStatus.REJECTED),
            ApplicationStatus.INTERVIEW_SCHEDULED, EnumSet.of(ApplicationStatus.SELECTED, ApplicationStatus.REJECTED),
            ApplicationStatus.SELECTED, EnumSet.noneOf(ApplicationStatus.class),
            ApplicationStatus.REJECTED, EnumSet.noneOf(ApplicationStatus.class));

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, foreignKey = @ForeignKey(name = "fk_applications_student"))
    @JsonIgnore
    private StudentProfile student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false, foreignKey = @ForeignKey(name = "fk_applications_job"))
    @JsonIgnore
    private Job job;

    @Size(max = 2048)
    @Column(name = "resume_url", length = 2048)
    private String resumeUrl;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "application_status", nullable = false, length = 24)
    private ApplicationStatus applicationStatus = ApplicationStatus.APPLIED;

    @CreationTimestamp
    @Column(name = "applied_at", nullable = false, updatable = false)
    private LocalDateTime appliedAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @JsonIgnore
    @OneToMany(mappedBy = "application", fetch = FetchType.LAZY)
    private List<Interview> interviews = new ArrayList<>();

    protected Application() {
        // Required by JPA.
    }

    public Application(StudentProfile student, Job job, String resumeUrl) {
        this.student = student;
        this.job = job;
        this.resumeUrl = resumeUrl;
        this.applicationStatus = ApplicationStatus.APPLIED;
    }

    public Long getId() {
        return id;
    }

    @JsonIgnore
    public StudentProfile getStudent() {
        return student;
    }

    @JsonIgnore
    public Job getJob() {
        return job;
    }

    public String getResumeUrl() {
        return resumeUrl;
    }

    public ApplicationStatus getApplicationStatus() {
        return applicationStatus;
    }

    public LocalDateTime getAppliedAt() {
        return appliedAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    @JsonIgnore
    public List<Interview> getInterviews() {
        return List.copyOf(interviews);
    }

    public void changeStatus(ApplicationStatus applicationStatus) {
        if (applicationStatus == null || !ALLOWED_STATUS_TRANSITIONS.get(this.applicationStatus).contains(applicationStatus)) {
            throw new com.hiretrack.exception.InvalidOperationException(
                    "Application status cannot transition from " + this.applicationStatus + " to " + applicationStatus + ".");
        }
        this.applicationStatus = applicationStatus;
    }

    public void updateResumeUrl(String resumeUrl) {
        this.resumeUrl = resumeUrl;
    }
}
