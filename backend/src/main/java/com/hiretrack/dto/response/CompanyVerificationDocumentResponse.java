package com.hiretrack.dto.response;

import java.time.LocalDateTime;
import com.hiretrack.entity.CompanyDocumentType;

/** Safe metadata only; filesystem storage keys and public URLs are never exposed. */
public record CompanyVerificationDocumentResponse(Long id, Long companyId, CompanyDocumentType documentType,
        String originalFilename, String contentType, Long fileSize, String checksum,
        Long uploadedByUserId, LocalDateTime uploadedAt) { }
