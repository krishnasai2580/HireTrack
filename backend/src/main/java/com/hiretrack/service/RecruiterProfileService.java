package com.hiretrack.service;

import com.hiretrack.dto.request.RecruiterProfileRequest;
import com.hiretrack.dto.response.RecruiterProfileResponse;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.CompanyRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecruiterProfileService {
    private final RecruiterProfileRepository profiles;
    private final UserRepository users;
    private final CompanyRepository companies;

    public RecruiterProfileService(RecruiterProfileRepository profiles, UserRepository users, CompanyRepository companies) {
        this.profiles = profiles; this.users = users; this.companies = companies;
    }

    @Transactional
    public RecruiterProfileResponse create(RecruiterProfileRequest request) {
        if (profiles.findByUser_Id(request.userId()).isPresent()) throw new ConflictException("A recruiter profile already exists for this user.");
        User user = users.findById(request.userId()).orElseThrow(() -> new ResourceNotFoundException("User not found: " + request.userId()));
        if (user.getRole() != UserRole.RECRUITER) throw new InvalidOperationException("The selected user does not have the recruiter role.");
        Company company = companies.findById(request.companyId()).orElseThrow(() -> new ResourceNotFoundException("Company not found: " + request.companyId()));
        return toResponse(profiles.save(new RecruiterProfile(user, company, request.designation())));
    }

    /** Atomically assigns the recruiter role and creates the associated profile for an admin. */
    @Transactional
    public RecruiterProfileResponse onboardByAdmin(RecruiterProfileRequest request) {
        User user = users.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + request.userId()));
        Company company = companies.findById(request.companyId())
                .orElseThrow(() -> new ResourceNotFoundException("Company not found: " + request.companyId()));

        if (profiles.findByUser_Id(user.getId()).isPresent()) {
            throw new ConflictException("A recruiter profile already exists for this user.");
        }
        if (company.getVerificationStatus() == VerificationStatus.REJECTED) {
            throw new InvalidOperationException("Recruiters cannot be onboarded to rejected companies.");
        }
        if (user.getRole() == UserRole.ADMIN) {
            throw new ConflictException("An ADMIN account cannot be onboarded or have its role changed.");
        }
        if (user.getRole() != UserRole.STUDENT || user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new InvalidOperationException("Only active student accounts are eligible for recruiter onboarding.");
        }

        user.promoteToRecruiter();
        users.save(user);
        RecruiterProfile profile = profiles.save(new RecruiterProfile(user, company, request.designation()));
        return toResponse(profile);
    }

    @Transactional(readOnly = true)
    public RecruiterProfileResponse getByUserId(Long userId) {
        return profiles.findByUser_Id(userId).map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter profile not found for user: " + userId));
    }

    private RecruiterProfileResponse toResponse(RecruiterProfile p) {
        return new RecruiterProfileResponse(p.getId(), p.getUser().getId(), p.getCompany().getId(), p.getDesignation());
    }
}
