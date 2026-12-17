package com.hiretrack.service;

import java.util.List;
import com.hiretrack.dto.request.JobRequest;
import com.hiretrack.dto.request.JobStatusRequest;
import com.hiretrack.dto.response.JobResponse;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.Job;
import com.hiretrack.entity.JobStatus;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.JobRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobService {
    private final JobRepository jobs;
    private final RecruiterProfileRepository recruiters;

    public JobService(JobRepository jobs, RecruiterProfileRepository recruiters) {
        this.jobs = jobs;
        this.recruiters = recruiters;
    }

    @Transactional
    public JobResponse createForRecruiter(Long authenticatedUserId, JobRequest request) {
        RecruiterProfile recruiter = recruiterFor(authenticatedUserId);
        Long ownedCompanyId = recruiter.getCompany().getId();
        if (!ownedCompanyId.equals(request.companyId())) {
            throw new AccessDeniedException("Recruiters can create jobs only for their own company.");
        }
        Company company = recruiter.getCompany();
        Job job = new Job(company, request.title().trim(), request.description().trim(), request.employmentType());
        job.updateDetails(request.title().trim(), request.description().trim(), request.location(), request.employmentType(),
                request.minimumCgpa(), request.graduationYear(), request.applicationDeadline());
        return toResponse(jobs.save(job));
    }

    @Transactional(readOnly = true)
    public List<JobResponse> findOpenJobs() {
        return jobs.findAllByJobStatus(JobStatus.OPEN).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public JobResponse getOpenById(Long id) {
        Job job = jobs.findById(id).orElseThrow(() -> new ResourceNotFoundException("Job not found: " + id));
        if (job.getJobStatus() != JobStatus.OPEN) {
            throw new ResourceNotFoundException("Job not found: " + id);
        }
        return toResponse(job);
    }

    @Transactional
    public JobResponse changeStatusForRecruiter(Long authenticatedUserId, Long jobId, JobStatusRequest request) {
        RecruiterProfile recruiter = recruiterFor(authenticatedUserId);
        Job job = jobs.findById(jobId).orElseThrow(() -> new ResourceNotFoundException("Job not found: " + jobId));
        if (!job.getCompany().getId().equals(recruiter.getCompany().getId())) {
            throw new AccessDeniedException("Recruiters can manage jobs only for their own company.");
        }
        if (request.jobStatus() == JobStatus.OPEN
                && recruiter.getCompany().getVerificationStatus() != com.hiretrack.entity.VerificationStatus.VERIFIED) {
            throw new com.hiretrack.exception.InvalidOperationException(
                    "Jobs can be published only by recruiters linked to a verified company.");
        }
        job.changeStatus(request.jobStatus());
        return toResponse(jobs.save(job));
    }

    private RecruiterProfile recruiterFor(Long userId) {
        return recruiters.findByUser_Id(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter profile not found for the authenticated user."));
    }

    private JobResponse toResponse(Job job) {
        return new JobResponse(job.getId(), job.getCompany().getId(), job.getTitle(), job.getDescription(), job.getLocation(),
                job.getEmploymentType(), job.getMinimumCgpa(), job.getGraduationYear(), job.getApplicationDeadline(),
                job.getJobStatus(), job.getCreatedAt());
    }
}
