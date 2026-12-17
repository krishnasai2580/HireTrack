package com.hiretrack.dto.response;

import java.time.LocalDateTime;

public record StudentEmailOtpResponse(String message, LocalDateTime expiresAt) { }
