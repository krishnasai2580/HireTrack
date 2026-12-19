package com.hiretrack.dto.response;

public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds, boolean mustChangePassword, UserResponse user) {
}
