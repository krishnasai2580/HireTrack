package com.hiretrack.entity;

import java.time.LocalDateTime;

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
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(
        name = "interviews",
        indexes = {
                @Index(name = "idx_interviews_application_date", columnList = "application_id, interview_date"),
                @Index(name = "idx_interviews_status_date", columnList = "interview_status, interview_date")
        })
public class Interview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "application_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_interviews_application"))
    @JsonIgnore
    private Application application;

    @NotNull
    @Column(name = "interview_date", nullable = false)
    private LocalDateTime interviewDate;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "interview_mode", nullable = false, length = 9)
    private InterviewMode interviewMode;

    @Size(max = 2048)
    @Column(name = "meeting_link", length = 2048)
    private String meetingLink;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "interview_status", nullable = false, length = 11)
    private InterviewStatus interviewStatus = InterviewStatus.SCHEDULED;

    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Interview() {
        // Required by JPA.
    }

    public Interview(Application application, LocalDateTime interviewDate, InterviewMode interviewMode) {
        this.application = application;
        this.interviewDate = interviewDate;
        this.interviewMode = interviewMode;
        this.interviewStatus = InterviewStatus.SCHEDULED;
    }

    public Long getId() {
        return id;
    }

    @JsonIgnore
    public Application getApplication() {
        return application;
    }

    public LocalDateTime getInterviewDate() {
        return interviewDate;
    }

    public InterviewMode getInterviewMode() {
        return interviewMode;
    }

    public String getMeetingLink() {
        return meetingLink;
    }

    public InterviewStatus getInterviewStatus() {
        return interviewStatus;
    }

    public String getRemarks() {
        return remarks;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void reschedule(LocalDateTime interviewDate) {
        this.interviewDate = interviewDate;
        this.interviewStatus = InterviewStatus.RESCHEDULED;
    }

    public void updateDetails(String meetingLink, String remarks) {
        this.meetingLink = meetingLink;
        this.remarks = remarks;
    }

    public void changeStatus(InterviewStatus interviewStatus) {
        this.interviewStatus = interviewStatus;
    }
}