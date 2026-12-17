package com.hiretrack.dto.response;

public record RecruiterWorkspaceProfileResponse(
        Long id,
        Long userId,
        String designation,
        CompanyResponse company) {
}
