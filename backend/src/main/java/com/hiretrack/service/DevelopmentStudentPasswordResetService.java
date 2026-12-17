package com.hiretrack.service;

import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.repository.UserRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Transactional implementation for the narrowly scoped development-only reset command. */
@Service
@Profile("dev")
public class DevelopmentStudentPasswordResetService {

    static final String TARGET_EMAIL = "hiretrack.test.20261215165139@example.com";
    static final String PASSWORD_ENVIRONMENT_VARIABLE = "HIRETRACK_DEV_STUDENT_RESET_PASSWORD";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public DevelopmentStudentPasswordResetService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void resetPassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalStateException(PASSWORD_ENVIRONMENT_VARIABLE + " must be configured for this one-time command.");
        }
        if (rawPassword.length() < 12 || rawPassword.length() > 128) {
            throw new IllegalArgumentException("The new password must contain between 12 and 128 characters.");
        }

        User user = users.findByEmailIgnoreCase(TARGET_EMAIL)
                .orElseThrow(() -> new IllegalStateException("The designated development student account was not found."));
        if (!TARGET_EMAIL.equalsIgnoreCase(user.getEmail()) || user.getRole() != UserRole.STUDENT) {
            throw new IllegalStateException("The designated account is not a STUDENT account; no changes were made.");
        }

        user.replacePasswordHash(passwordEncoder.encode(rawPassword));
        users.save(user);
    }
}
