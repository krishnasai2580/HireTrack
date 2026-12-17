package com.hiretrack.dto.response;

public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds, UserResponse user) {
}