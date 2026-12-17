package com.hiretrack.dto.response;

import com.hiretrack.entity.VerificationDocumentType;
import java.time.LocalDateTime;

public record StudentVerificationDocumentResponse(Long id, VerificationDocumentType documentType,
        String originalFilename, String contentType, Long fileSize, LocalDateTime uploadedAt) { }
