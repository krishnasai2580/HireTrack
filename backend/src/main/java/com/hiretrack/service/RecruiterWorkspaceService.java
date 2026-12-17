package com.hiretrack.service;

import java.util.Set;
import com.hiretrack.dto.response.AdminPagedResponse;
import com.hiretrack.dto.response.CompanyResponse;
import com.hiretrack.dto.response.JobResponse;
import com.hiretrack.dto.response.RecruiterDashboardResponse;
import com.hiretrack.dto.response.RecruiterWorkspaceProfileResponse;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.Job;
import com.hiretrack.entity.JobStatus;
import com.hiretrack.entity.InterviewStatus;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.ApplicationRepository;
import com.hiretrack.repository.InterviewRepository;
import com.hiretrack.repository.JobRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RecruiterWorkspaceService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> JOB_SORTS = Set.of("id", "title", "createdAt", "jobStatus");

    private final RecruiterProfileRepository recruiters;
    private final JobRepository jobs;
    private final ApplicationRepository applications;
    private final InterviewRepository interviews;

    public RecruiterWorkspaceService(RecruiterProfileRepository recruiters, JobRepository jobs,
            ApplicationRepository applications, InterviewRepository interviews) {
        this.recruiters = recruiters;
        this.jobs = jobs;
        this.applications = applications;
        this.interviews = interviews;
    }

    public RecruiterWorkspaceProfileResponse profile(Long authenticatedUserId) {
        RecruiterProfile recruiter = recruiterFor(authenticatedUserId);
        Company company = recruiter.getCompany();
        CompanyResponse companyResponse = new CompanyResponse(company.getId(), company.getCompanyName(),
                company.getDescription(), company.getWebsite(), company.getIndustry(), company.getLocation(),
                company.getVerificationStatus(), company.getCreatedAt());
        return new RecruiterWorkspaceProfileResponse(recruiter.getId(), recruiter.getUser().getId(),
                recruiter.getDesignation(), companyResponse);
    }

    public AdminPagedResponse<JobResponse> jobs(Long authenticatedUserId, Pageable pageable) {
        RecruiterProfile recruiter = recruiterFor(authenticatedUserId);
        if (pageable.getSort().stream().anyMatch(order -> !JOB_SORTS.contains(order.getProperty()))) {
            throw new InvalidOperationException("The requested sort field is not supported for this listing.");
        }
        Pageable safePageable = PageRequest.of(pageable.getPageNumber(),
                Math.min(pageable.getPageSize(), MAX_PAGE_SIZE), pageable.getSort());
        Page<JobResponse> page = jobs.findAllByCompany_Id(recruiter.getCompany().getId(), safePageable)
                .map(this::toJobResponse);
        return new AdminPagedResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast());
    }

    public RecruiterDashboardResponse dashboard(Long authenticatedUserId) {
        Long companyId = recruiterFor(authenticatedUserId).getCompany().getId();
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        return new RecruiterDashboardResponse(
                jobs.countByCompany_Id(companyId),
                jobs.countByCompany_IdAndJobStatus(companyId, JobStatus.OPEN),
                applications.countByJob_Company_Id(companyId),
                interviews.countByApplication_Job_Company_IdAndInterviewStatusAndInterviewDateGreaterThanEqual(
                        companyId, InterviewStatus.SCHEDULED, now)
                        + interviews.countByApplication_Job_Company_IdAndInterviewStatusAndInterviewDateGreaterThanEqual(
                                companyId, InterviewStatus.RESCHEDULED, now));
    }

    private RecruiterProfile recruiterFor(Long userId) {
        return recruiters.findByUser_Id(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Recruiter profile not found for the authenticated user."));
    }

    private JobResponse toJobResponse(Job job) {
        return new JobResponse(job.getId(), job.getCompany().getId(), job.getTitle(), job.getDescription(),
                job.getLocation(), job.getEmploymentType(), job.getMinimumCgpa(), job.getGraduationYear(),
                job.getApplicationDeadline(), job.getJobStatus(), job.getCreatedAt());
    }
}
