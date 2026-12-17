package com.hiretrack.dto.request;

import java.time.LocalDateTime;
import com.hiretrack.entity.InterviewMode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Size;

public record InterviewRequest(@NotNull @Positive Long applicationId, @NotNull @Future LocalDateTime interviewDate,
        @NotNull InterviewMode interviewMode, @Size(max = 2048) String meetingLink, String remarks) {
}