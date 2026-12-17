package com.hiretrack.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** A student identity is deliberately omitted; it comes from the verified access token. */
public record ApplicationRequest(@NotNull @Positive Long jobId, @Size(max = 2048) String resumeUrl) {
}