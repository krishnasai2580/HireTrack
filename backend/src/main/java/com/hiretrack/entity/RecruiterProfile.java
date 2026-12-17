package com.hiretrack.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Column;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Size;

@Entity
@Table(name = "recruiter_profiles")
public class RecruiterProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            unique = true,
            foreignKey = @ForeignKey(name = "fk_recruiter_profiles_user"))
    @JsonIgnore
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "company_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_recruiter_profiles_company"))
    @JsonIgnore
    private Company company;

    @Size(max = 120)
    @Column(name = "designation", length = 120)
    private String designation;

    protected RecruiterProfile() {
        // Required by JPA.
    }

    public RecruiterProfile(User user, Company company, String designation) {
        this.user = user;
        this.company = company;
        this.designation = designation;
    }

    public Long getId() {
        return id;
    }

    @JsonIgnore
    public User getUser() {
        return user;
    }

    @JsonIgnore
    public Company getCompany() {
        return company;
    }

    public String getDesignation() {
        return designation;
    }

    public void updateDesignation(String designation) {
        this.designation = designation;
    }

    public void changeCompany(Company company) {
        this.company = company;
    }
}