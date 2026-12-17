package com.hiretrack.service;

import java.time.LocalDateTime;
import java.util.List;
import com.hiretrack.dto.request.ApplicationRequest;
import com.hiretrack.dto.request.ApplicationStatusRequest;
import com.hiretrack.dto.request.NotificationRequest;
import com.hiretrack.dto.response.ApplicationResponse;
import com.hiretrack.dto.response.ApplicationStatusResponse;
import com.hiretrack.dto.response.RecruiterApplicationResponse;
import com.hiretrack.entity.Application;
import com.hiretrack.entity.Job;
import com.hiretrack.entity.JobStatus;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.entity.StudentProfile;
import com.hiretrack.entity.ProfileCategory;
import com.hiretrack.entity.StudentVerificationStatus;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.ApplicationRepository;
import com.hiretrack.repository.JobRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.StudentProfileRepository;
import com.hiretrack.repository.StudentVerificationRequestRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicationService {
    private final ApplicationRepository applications;
    private final StudentProfileRepository students;
    private final RecruiterProfileRepository recruiters;
    private final JobRepository jobs;
    private final NotificationService notifications;
    private final StudentVerificationRequestRepository verifications;

    @Autowired
    public ApplicationService(ApplicationRepository applications, StudentProfileRepository students,
            RecruiterProfileRepository recruiters, JobRepository jobs, NotificationService notifications,
            StudentVerificationRequestRepository verifications) {
        this.applications = applications;
        this.students = students;
        this.recruiters = recruiters;
        this.jobs = jobs;
        this.notifications = notifications;
        this.verifications = verifications;
    }

    /** Fail-closed constructor for isolated service tests that do not exercise applications. */
    public ApplicationService(ApplicationRepository applications, StudentProfileRepository students,
            RecruiterProfileRepository recruiters, JobRepository jobs, NotificationService notifications) {
        this(applications, students, recruiters, jobs, notifications, null);
    }

    @Transactional
    public ApplicationResponse applyForStudent(Long authenticatedUserId, ApplicationRequest request) {
        StudentProfile student = students.findByUser_Id(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found for the authenticated user."));
        requireVerifiedStudent(student);
        Job job = jobs.findById(request.jobId())
                .orElseThrow(() -> new ResourceNotFoundException("Job not found: " + request.jobId()));
        if (applications.existsByStudent_IdAndJob_Id(student.getId(), job.getId())) {
            throw new ConflictException("This student has already applied to this job.");
        }
        if (student.getResumeStorageKey() == null) {
            throw new InvalidOperationException("Upload a valid PDF resume before applying for jobs.");
        }
        if (job.getJobStatus() != JobStatus.OPEN) {
            throw new InvalidOperationException("Applications are accepted only for open jobs.");
        }
        if (job.getApplicationDeadline() != null && job.getApplicationDeadline().isBefore(LocalDateTime.now())) {
            throw new InvalidOperationException("The application deadline has passed.");
        }
        // Resume access is served through the authenticated download endpoint, never a client-provided URL.
        Application application = applications.save(new Application(student, job, null));
        for (RecruiterProfile recruiter : recruiters.findAllByCompany_Id(job.getCompany().getId())) {
            notifications.create(new NotificationRequest(recruiter.getUser().getId(), "New job application",
                    "A student applied for " + job.getTitle() + "."));
        }
        return toResponse(application);
    }

    private void requireVerifiedStudent(StudentProfile student) {
        if (verifications == null) {
            throw new InvalidOperationException("Student verification is required before applying for jobs.");
        }
        var latest = verifications.findFirstByStudentProfile_User_IdOrderBySubmittedAtDescIdDesc(
                student.getUser().getId()).orElse(null);
        if (latest == null || latest.getStatus() != StudentVerificationStatus.VERIFIED
                || student.getProfileCategory() == null || latest.getProfileCategory() != student.getProfileCategory()
                || student.getUser().getEmail() == null
                || !student.getUser().getEmail().equalsIgnoreCase(latest.getVerifiedPersonalEmail())
                || latest.getEmailVerifiedAt() == null || !latest.hasValidCategoryDocuments()
                || (student.getProfileCategoryChangedAt() != null
                    && !latest.getEmailVerifiedAt().isAfter(student.getProfileCategoryChangedAt()))) {
            throw new InvalidOperationException("Complete student verification for your current profile category before applying.");
        }
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> findForStudent(Long authenticatedUserId) {
        StudentProfile student = students.findByUser_Id(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found for the authenticated user."));
        return applications.findAllByStudent_Id(student.getId()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<RecruiterApplicationResponse> findForRecruiter(Long authenticatedUserId, Long jobId) {
        RecruiterProfile recruiter = recruiters.findByUser_Id(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter profile not found for the authenticated user."));
        Job job = jobs.findById(jobId).orElseThrow(() -> new ResourceNotFoundException("Job not found: " + jobId));
        if (!job.getCompany().getId().equals(recruiter.getCompany().getId())) {
            throw new AccessDeniedException("You do not have permission to view applications for this job.");
        }
        return applications.findAllByJob_Id(job.getId()).stream().map(this::toRecruiterResponse).toList();
    }

    @Transactional
    public ApplicationStatusResponse changeStatusForRecruiter(Long authenticatedUserId, Long applicationId,
            ApplicationStatusRequest request) {
        RecruiterProfile recruiter = recruiters.findByUser_Id(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter profile not found for the authenticated user."));
        Application application = applications.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found: " + applicationId));
        if (!application.getJob().getCompany().getId().equals(recruiter.getCompany().getId())) {
            throw new AccessDeniedException("Recruiters can update applications only for their own company's jobs.");
        }

        application.changeStatus(request.applicationStatus());
        Application saved = applications.save(application);
        notifications.create(new NotificationRequest(saved.getStudent().getUser().getId(), "Application status updated",
                "Your application for " + saved.getJob().getTitle() + " is now "
                        + saved.getApplicationStatus().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ') + "."));
        return new ApplicationStatusResponse(saved.getId(), saved.getApplicationStatus(), saved.getUpdatedAt());
    }

    private ApplicationResponse toResponse(Application application) {
        return new ApplicationResponse(application.getId(), application.getStudent().getId(),
                application.getJob().getId(), application.getResumeUrl(), application.getApplicationStatus(),
                application.getAppliedAt(), application.getJob().getTitle(), application.getJob().getCompany().getCompanyName(),
                application.getJob().getJobStatus());
    }

    private RecruiterApplicationResponse toRecruiterResponse(Application application) {
        StudentProfile student = application.getStudent();
        return new RecruiterApplicationResponse(application.getId(), student.getId(), application.getJob().getId(),
                application.getJob().getTitle(), student.getUser().getFullName(), student.getUser().getEmail(),
                student.getDepartment(), student.getGraduationYear(), student.getCgpa(), null,
                student.getResumeStorageKey() != null, student.getResumeOriginalFilename(),
                application.getApplicationStatus(), application.getAppliedAt());
    }
}
