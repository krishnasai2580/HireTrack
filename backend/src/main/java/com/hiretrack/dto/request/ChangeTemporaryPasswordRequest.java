package com.hiretrack.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeTemporaryPasswordRequest(@NotBlank @Size(min = 12, max = 128) String newPassword) {
    @Override public String toString() { return "ChangeTemporaryPasswordRequest[newPassword=[REDACTED]]"; }
}
