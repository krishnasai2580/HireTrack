package com.hiretrack.dto.request;

import com.hiretrack.entity.ApplicationStatus;
import jakarta.validation.constraints.NotNull;

public record ApplicationStatusRequest(@NotNull ApplicationStatus applicationStatus) {
}
