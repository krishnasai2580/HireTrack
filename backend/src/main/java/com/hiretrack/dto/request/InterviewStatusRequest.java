package com.hiretrack.dto.request;

import com.hiretrack.entity.InterviewStatus;
import jakarta.validation.constraints.NotNull;

public record InterviewStatusRequest(@NotNull InterviewStatus interviewStatus) {
}