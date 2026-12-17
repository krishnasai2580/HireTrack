package com.hiretrack.service;

import java.util.Set;

import com.hiretrack.dto.response.AdminApplicationResponse;
import com.hiretrack.dto.response.AdminDashboardResponse;
import com.hiretrack.dto.response.AdminPagedResponse;
import com.hiretrack.dto.response.CompanyResponse;
import com.hiretrack.dto.response.AdminCompanyResponse;
import com.hiretrack.dto.response.JobResponse;
import com.hiretrack.dto.response.RecruiterProfileResponse;
import com.hiretrack.dto.response.UserResponse;
import com.hiretrack.entity.Application;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.Job;
import com.hiretrack.entity.JobStatus;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.repository.ApplicationRepository;
import com.hiretrack.repository.CompanyRepository;
import com.hiretrack.repository.InterviewRepository;
import com.hiretrack.repository.JobRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminManagementService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> STUDENT_SORTS = Set.of("id", "fullName", "email", "createdAt", "accountStatus");
    private static final Set<String> RECRUITER_SORTS = Set.of("id", "designation");
    private static final Set<String> COMPANY_SORTS = Set.of("id", "companyName", "createdAt", "verificationStatus");
    private static final Set<String> JOB_SORTS = Set.of("id", "title", "createdAt", "jobStatus");
    private static final Set<String> APPLICATION_SORTS = Set.of("id", "appliedAt", "applicationStatus");

    private final UserRepository users;
    private final RecruiterProfileRepository recruiters;
    private final CompanyRepository companies;
    private final JobRepository jobs;
    private final ApplicationRepository applications;
    private final InterviewRepository interviews;

    public AdminManagementService(UserRepository users, RecruiterProfileRepository recruiters,
            CompanyRepository companies, JobRepository jobs, ApplicationRepository applications,
            InterviewRepository interviews) {
        this.users = users;
        this.recruiters = recruiters;
        this.companies = companies;
        this.jobs = jobs;
        this.applications = applications;
        this.interviews = interviews;
    }

    public AdminDashboardResponse dashboard() {
        return new AdminDashboardResponse(
                users.countByRole(UserRole.STUDENT),
                users.countByRole(UserRole.RECRUITER),
                companies.count(),
                companies.countByVerificationStatus(VerificationStatus.PENDING),
                companies.countByVerificationStatus(VerificationStatus.VERIFIED),
                companies.countByVerificationStatus(VerificationStatus.REJECTED),
                jobs.count(),
                jobs.countByJobStatus(JobStatus.OPEN),
                applications.count(),
                interviews.count());
    }

    public AdminPagedResponse<UserResponse> students(Pageable pageable) {
        Page<UserResponse> page = users.findAllByRole(UserRole.STUDENT, normalize(pageable, STUDENT_SORTS))
                .map(this::toUserResponse);
        return response(page);
    }

    public AdminPagedResponse<RecruiterProfileResponse> recruiters(Pageable pageable) {
        Page<RecruiterProfileResponse> page = recruiters.findAll(normalize(pageable, RECRUITER_SORTS))
                .map(this::toRecruiterResponse);
        return response(page);
    }

    public AdminPagedResponse<AdminCompanyResponse> companies(Pageable pageable) {
        Page<AdminCompanyResponse> page = companies.findAll(normalize(pageable, COMPANY_SORTS)).map(this::toAdminCompanyResponse);
        return response(page);
    }

    public AdminPagedResponse<JobResponse> jobs(Pageable pageable) {
        Page<JobResponse> page = jobs.findAll(normalize(pageable, JOB_SORTS)).map(this::toJobResponse);
        return response(page);
    }

    public AdminPagedResponse<AdminApplicationResponse> applications(Pageable pageable) {
        Page<AdminApplicationResponse> page = applications.findAll(normalize(pageable, APPLICATION_SORTS))
                .map(this::toApplicationResponse);
        return response(page);
    }

    private Pageable normalize(Pageable pageable, Set<String> allowedSorts) {
        if (pageable.getSort().stream().anyMatch(order -> !allowedSorts.contains(order.getProperty()))) {
            throw new InvalidOperationException("The requested sort field is not supported for this listing.");
        }
        int size = Math.min(pageable.getPageSize(), MAX_PAGE_SIZE);
        return PageRequest.of(pageable.getPageNumber(), size, pageable.getSort());
    }

    private <T> AdminPagedResponse<T> response(Page<T> page) {
        return new AdminPagedResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast());
    }

    private UserResponse toUserResponse(User user) {
        return new UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(),
                user.getRole(), user.getAccountStatus());
    }

    private RecruiterProfileResponse toRecruiterResponse(RecruiterProfile profile) {
        return new RecruiterProfileResponse(profile.getId(), profile.getUser().getId(),
                profile.getCompany().getId(), profile.getDesignation());
    }

    private CompanyResponse toCompanyResponse(Company company) {
        return new CompanyResponse(company.getId(), company.getCompanyName(), company.getDescription(),
                company.getWebsite(), company.getIndustry(), company.getLocation(),
                company.getVerificationStatus(), company.getCreatedAt());
    }

    private AdminCompanyResponse toAdminCompanyResponse(Company company) {
        return new AdminCompanyResponse(company.getId(), company.getCompanyName(), company.getLegalName(),
                company.getLegalForm(), company.getCinLlpin(), company.getGstin(), company.getOfficialBusinessEmail(),
                company.getRegisteredAddress(), company.getIncorporationDate(), company.getDescription(),
                company.getWebsite(), company.getIndustry(), company.getLocation(), company.getVerificationStatus(),
                company.getReviewer() == null ? null : company.getReviewer().getId(), company.getReviewedAt(),
                company.getReviewReason(), company.getCreatedAt());
    }

    private JobResponse toJobResponse(Job job) {
        return new JobResponse(job.getId(), job.getCompany().getId(), job.getTitle(), job.getDescription(),
                job.getLocation(), job.getEmploymentType(), job.getMinimumCgpa(), job.getGraduationYear(),
                job.getApplicationDeadline(), job.getJobStatus(), job.getCreatedAt());
    }

    private AdminApplicationResponse toApplicationResponse(Application application) {
        return new AdminApplicationResponse(application.getId(), application.getStudent().getId(),
                application.getJob().getId(), application.getApplicationStatus(), application.getAppliedAt());
    }
}
