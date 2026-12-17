package com.hiretrack.dto.response;

import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.UserRole;

public record UserResponse(Long id, String fullName, String email, String phone, UserRole role, AccountStatus accountStatus) {
}