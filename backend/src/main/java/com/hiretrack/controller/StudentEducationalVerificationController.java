package com.hiretrack.controller;

import com.hiretrack.dto.request.ProfileCategoryRequest;
import com.hiretrack.dto.request.StudentVerificationSubmissionRequest;
import com.hiretrack.dto.response.StudentVerificationResponse;
import com.hiretrack.dto.response.StudentVerificationStateResponse;
import com.hiretrack.entity.VerificationDocumentType;
import com.hiretrack.security.JwtUserId;
import com.hiretrack.service.StudentEducationalVerificationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/students/me/verification")
@PreAuthorize("hasRole('STUDENT')")
public class StudentEducationalVerificationController {
    private final StudentEducationalVerificationService verification;

    public StudentEducationalVerificationController(StudentEducationalVerificationService verification) {
        this.verification = verification;
    }

    @GetMapping
    public StudentVerificationStateResponse state(@AuthenticationPrincipal Jwt jwt) {
        return verification.state(JwtUserId.fromVerifiedToken(jwt));
    }

    @PutMapping("/category")
    public StudentVerificationStateResponse updateCategory(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ProfileCategoryRequest request) {
        return verification.updateCategory(JwtUserId.fromVerifiedToken(jwt), request.profileCategory());
    }

    @GetMapping("/history")
    public List<StudentVerificationResponse> history(@AuthenticationPrincipal Jwt jwt) {
        return verification.history(JwtUserId.fromVerifiedToken(jwt));
    }

    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<StudentVerificationResponse> submit(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestPart("submission") StudentVerificationSubmissionRequest submission,
            @RequestParam("documentTypes") List<VerificationDocumentType> documentTypes,
            @RequestPart("files") List<MultipartFile> files) {
        return ResponseEntity.status(HttpStatus.CREATED).body(verification.submit(
                JwtUserId.fromVerifiedToken(jwt), submission, documentTypes, files));
    }

    @GetMapping("/documents/{documentId}")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt jwt, @PathVariable Long documentId) {
        return verification.asDownload(verification.downloadForStudent(JwtUserId.fromVerifiedToken(jwt), documentId));
    }
}
