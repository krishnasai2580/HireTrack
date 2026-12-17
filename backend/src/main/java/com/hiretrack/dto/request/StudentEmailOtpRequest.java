package com.hiretrack.dto.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Contains only the submitted code; its string representation is deliberately redacted. */
public final class StudentEmailOtpRequest {
    @NotBlank
    @Pattern(regexp = "[0-9]{6}", message = "OTP must contain exactly six digits.")
    private final String otp;

    @JsonCreator
    public StudentEmailOtpRequest(@JsonProperty("otp") String otp) {
        this.otp = otp;
    }

    public String getOtp() { return otp; }

    @JsonAnySetter
    public void rejectAdditionalFields(String name, Object value) {
        throw new IllegalArgumentException("Only the OTP value may be submitted.");
    }

    @Override
    public String toString() { return "StudentEmailOtpRequest[otp=[REDACTED]]"; }
}
