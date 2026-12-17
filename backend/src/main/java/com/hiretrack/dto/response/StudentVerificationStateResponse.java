package com.hiretrack.dto.response;

import com.hiretrack.entity.ProfileCategory;

public record StudentVerificationStateResponse(ProfileCategory profileCategory, boolean emailVerified,
        boolean verifiedForCurrentCategory, StudentVerificationResponse latestRequest) { }
