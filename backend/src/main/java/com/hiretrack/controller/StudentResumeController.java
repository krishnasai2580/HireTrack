package com.hiretrack.controller;

import com.hiretrack.dto.response.StudentResumeResponse;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.StudentResumeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/students/me/resume")
@PreAuthorize("hasRole('STUDENT')")
public class StudentResumeController {
    private final StudentResumeService resumes;
    public StudentResumeController(StudentResumeService resumes) { this.resumes = resumes; }

    @GetMapping
    public StudentResumeResponse metadata(@AuthenticationPrincipal Jwt jwt) {
        return resumes.metadataForStudent(JwtUserId.fromVerifiedToken(jwt));
    }

    @PutMapping(consumes = "multipart/form-data")
    public StudentResumeResponse replace(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file) {
        return resumes.replaceForStudent(JwtUserId.fromVerifiedToken(jwt), file);
    }

    @GetMapping("/download")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt jwt) {
        return resumes.asDownload(resumes.ownResume(JwtUserId.fromVerifiedToken(jwt)));
    }
}
