package com.hiretrack.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetCompletionRequest(
        @NotBlank @Size(min = 40, max = 100) String token,
        @NotBlank @Size(min = 12, max = 128) String newPassword) {
    @Override public String toString() { return "PasswordResetCompletionRequest[token=[REDACTED], newPassword=[REDACTED]]"; }
}
