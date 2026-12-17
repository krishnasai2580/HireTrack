package com.hiretrack.dto.response;

import java.time.LocalDateTime;
import com.hiretrack.entity.InterviewMode;
import com.hiretrack.entity.InterviewStatus;

public record InterviewResponse(Long id, Long applicationId, LocalDateTime interviewDate,
        InterviewMode interviewMode, String meetingLink, InterviewStatus interviewStatus,
        String remarks, LocalDateTime createdAt) {
}