package com.hiretrack.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserRegistrationRequest(
        @NotBlank @Size(max = 160) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 12, max = 128) String password,
        @Size(max = 30) String phone) {

    @Override
    public String toString() {
        return "UserRegistrationRequest[fullName=" + fullName + ", email=" + email
                + ", password=[REDACTED], phone=" + phone + "]";
    }
}
