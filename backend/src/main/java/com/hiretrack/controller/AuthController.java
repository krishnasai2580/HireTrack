package com.hiretrack.controller;

import com.hiretrack.dto.request.LoginRequest;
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

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserService users;
    private final AuthenticationService authentication;

    public AuthController(UserService users, AuthenticationService authentication) {
        this.users = users;
        this.authentication = authentication;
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
}