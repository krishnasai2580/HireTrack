package com.hiretrack.dto.response;

import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.PasswordResetRequestStatus;
import com.hiretrack.entity.UserRole;
import java.time.LocalDateTime;

public record AdminPasswordResetRequestResponse(
        Long id,
        Long userId,
        String fullName,
        String email,
        UserRole role,
        AccountStatus accountStatus,
        PasswordResetRequestStatus status,
        LocalDateTime requestedAt,
        Long reviewerId,
        LocalDateTime reviewedAt,
        String reviewReason,
        LocalDateTime completedAt,
        LocalDateTime temporaryCredentialExpiresAt,
        LocalDateTime temporaryCredentialConsumedAt,
        LocalDateTime temporaryCredentialInvalidatedAt) {
}
