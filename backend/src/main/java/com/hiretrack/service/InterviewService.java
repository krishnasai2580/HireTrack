package com.hiretrack.service;

import java.util.List;
import com.hiretrack.dto.request.InterviewRequest;
import com.hiretrack.dto.request.InterviewStatusRequest;
import com.hiretrack.dto.request.NotificationRequest;
import com.hiretrack.dto.response.InterviewResponse;
import com.hiretrack.entity.Application;
import com.hiretrack.entity.Interview;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.ApplicationRepository;
import com.hiretrack.repository.InterviewRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InterviewService {
    private final InterviewRepository interviews;
    private final ApplicationRepository applications;
    private final RecruiterProfileRepository recruiters;
    private final NotificationService notifications;

    public InterviewService(InterviewRepository interviews, ApplicationRepository applications,
            RecruiterProfileRepository recruiters, NotificationService notifications) {
        this.interviews = interviews;
        this.applications = applications;
        this.recruiters = recruiters;
        this.notifications = notifications;
    }

    @Transactional
    public InterviewResponse createForRecruiter(Long authenticatedUserId, InterviewRequest request) {
        RecruiterProfile recruiter = recruiterFor(authenticatedUserId);
        Application application = applications.findById(request.applicationId())
                .orElseThrow(() -> new ResourceNotFoundException("Application not found: " + request.applicationId()));
        requireRecruiterOwnsApplication(recruiter, application);
        Interview interview = new Interview(application, request.interviewDate(), request.interviewMode());
        interview.updateDetails(request.meetingLink(), request.remarks());
        Interview saved = interviews.save(interview);
        notifications.create(new NotificationRequest(application.getStudent().getUser().getId(), "Interview scheduled",
                "An interview was scheduled for your application to " + application.getJob().getTitle() + "."));
        return toResponse(saved);
    }

    @Transactional
    public InterviewResponse changeStatusForRecruiter(Long authenticatedUserId, Long interviewId,
            InterviewStatusRequest request) {
        RecruiterProfile recruiter = recruiterFor(authenticatedUserId);
        Interview interview = interviews.findById(interviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview not found: " + interviewId));
        requireRecruiterOwnsApplication(recruiter, interview.getApplication());
        interview.changeStatus(request.interviewStatus());
        Interview saved = interviews.save(interview);
        notifications.create(new NotificationRequest(interview.getApplication().getStudent().getUser().getId(),
                "Interview updated", "The interview for " + interview.getApplication().getJob().getTitle()
                        + " is now " + request.interviewStatus().name().toLowerCase(java.util.Locale.ROOT) + "."));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<InterviewResponse> findForUser(Long authenticatedUserId, UserRole role, Long applicationId) {
        Application application = applications.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found: " + applicationId));
        if (role == UserRole.STUDENT) {
            if (!application.getStudent().getUser().getId().equals(authenticatedUserId)) {
                throw new AccessDeniedException("You do not have permission to view this interview.");
            }
        } else if (role == UserRole.RECRUITER) {
            requireRecruiterOwnsApplication(recruiterFor(authenticatedUserId), application);
        } else {
            throw new AccessDeniedException("This account cannot access interview details.");
        }
        return interviews.findAllByApplication_Id(applicationId).stream().map(this::toResponse).toList();
    }

    private RecruiterProfile recruiterFor(Long userId) {
        return recruiters.findByUser_Id(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter profile not found for the authenticated user."));
    }

    private void requireRecruiterOwnsApplication(RecruiterProfile recruiter, Application application) {
        if (!application.getJob().getCompany().getId().equals(recruiter.getCompany().getId())) {
            throw new AccessDeniedException("Recruiters can manage interviews only for their own company's jobs.");
        }
    }

    private InterviewResponse toResponse(Interview interview) {
        return new InterviewResponse(interview.getId(), interview.getApplication().getId(), interview.getInterviewDate(),
                interview.getInterviewMode(), interview.getMeetingLink(), interview.getInterviewStatus(),
                interview.getRemarks(), interview.getCreatedAt());
    }
}
