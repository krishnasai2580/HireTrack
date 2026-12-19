package com.hiretrack.controller;

import com.hiretrack.dto.request.LoginRequest;
import com.hiretrack.dto.request.ChangeTemporaryPasswordRequest;
import com.hiretrack.dto.request.UserRegistrationRequest;
import com.hiretrack.dto.response.LoginResponse;
import com.hiretrack.dto.response.UserResponse;
import com.hiretrack.service.AuthenticationService;
import com.hiretrack.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.hiretrack.security.JwtUserId;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserService users;
    private final AuthenticationService authentication;
    private final com.hiretrack.service.PasswordResetService passwordResets;

    @Autowired
    public AuthController(UserService users, AuthenticationService authentication,
            com.hiretrack.service.PasswordResetService passwordResets) {
        this.users = users;
        this.authentication = authentication;
        this.passwordResets = passwordResets;
    }

    /** Compatibility constructor for isolated controller tests that exercise only registration and login. */
    public AuthController(UserService users, AuthenticationService authentication) {
        this(users, authentication, null);
    }

    /** Registration works only when the BCrypt PasswordEncoder bean is configured. */
    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody UserRegistrationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(users.register(request));
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authentication.login(request);
    }

    @PostMapping("/password/change")
    public ResponseEntity<Void> changeTemporaryPassword(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangeTemporaryPasswordRequest request) {
        passwordResets.changeTemporaryPassword(JwtUserId.fromVerifiedToken(jwt), request.newPassword());
        return ResponseEntity.noContent().build();
    }
}
