package com.hiretrack.controller;

import com.hiretrack.dto.request.StudentProfileRequest;
import com.hiretrack.dto.response.StudentProfileResponse;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.StudentProfileService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/students")
public class StudentController {
    private final StudentProfileService profiles;

    public StudentController(StudentProfileService profiles) {
        this.profiles = profiles;
    }

    @PostMapping("/me/profile")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StudentProfileResponse> create(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StudentProfileRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(profiles.create(JwtUserId.fromVerifiedToken(jwt), request));
    }

    @GetMapping("/me/profile")
    @PreAuthorize("hasRole('STUDENT')")
    public StudentProfileResponse getOwnProfile(@AuthenticationPrincipal Jwt jwt) {
        return profiles.getByUserId(JwtUserId.fromVerifiedToken(jwt));
    }

    @PutMapping("/me/profile")
    @PreAuthorize("hasRole('STUDENT')")
    public StudentProfileResponse updateOwnProfile(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StudentProfileRequest request) {
        return profiles.update(JwtUserId.fromVerifiedToken(jwt), request);
    }
}
