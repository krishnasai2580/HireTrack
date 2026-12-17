package com.hiretrack.controller;

import com.hiretrack.dto.request.StudentEmailOtpRequest;
import com.hiretrack.dto.response.StudentEmailOtpResponse;
import com.hiretrack.dto.response.StudentEmailOtpVerificationResponse;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.StudentEmailOtpService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api/students/me/verification/email-otp")
public class StudentVerificationController {
    private final StudentEmailOtpService otp;

    public StudentVerificationController(StudentEmailOtpService otp) {
        this.otp = otp;
    }

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StudentEmailOtpResponse> send(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.accepted().body(new StudentEmailOtpResponse(
                "A verification code was sent to your registered email.",
                otp.sendCode(JwtUserId.fromVerifiedToken(jwt))));
    }

    @PostMapping("/verify")
    @PreAuthorize("hasRole('STUDENT')")
    public StudentEmailOtpVerificationResponse verify(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StudentEmailOtpRequest request) {
        var outcome = otp.verifyCode(JwtUserId.fromVerifiedToken(jwt), request.getOtp());
        return switch (outcome) {
            case VERIFIED -> new StudentEmailOtpVerificationResponse(true, "Email verification succeeded.");
            case INCORRECT -> throw new InvalidOperationException("The verification code is incorrect.");
            case EXPIRED -> throw new ConflictException("The verification code has expired. Request a new code.");
            case CONSUMED -> throw new ConflictException("The verification code has already been used.");
            case TOO_MANY_ATTEMPTS -> throw new ConflictException("The verification attempt limit has been reached.");
            case NO_ACTIVE_CHALLENGE -> throw new ConflictException("No active verification code was found. Request a new code.");
        };
    }
}
