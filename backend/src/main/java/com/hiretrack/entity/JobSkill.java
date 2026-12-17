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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Entity
@Table(
        name = "job_skills",
        uniqueConstraints = @UniqueConstraint(name = "uq_job_skills_job_name", columnNames = {"job_id", "skill_name"}),
        indexes = @Index(name = "idx_job_skills_name", columnList = "skill_name"))
public class JobSkill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false, foreignKey = @ForeignKey(name = "fk_job_skills_job"))
    @JsonIgnore
    private Job job;

    @NotBlank
    @Size(max = 100)
    @Column(name = "skill_name", nullable = false, length = 100)
    private String skillName;

    protected JobSkill() {
        // Required by JPA.
    }

    public JobSkill(Job job, String skillName) {
        this.job = job;
        this.skillName = skillName;
    }

    public Long getId() {
        return id;
    }

    @JsonIgnore
    public Job getJob() {
        return job;
    }

    public String getSkillName() {
        return skillName;
    }
}