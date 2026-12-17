package com.hiretrack.dto.request;

import com.hiretrack.entity.JobStatus;
import jakarta.validation.constraints.NotNull;

public record JobStatusRequest(@NotNull JobStatus jobStatus) {
}