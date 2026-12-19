package com.hiretrack.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminTemporaryPasswordRequest(@NotBlank @Size(min = 12, max = 128) String temporaryPassword) {
    @Override public String toString() { return "AdminTemporaryPasswordRequest[temporaryPassword=[REDACTED]]"; }
}
