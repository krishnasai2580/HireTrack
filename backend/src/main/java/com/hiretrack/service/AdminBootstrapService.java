package com.hiretrack.service;

import com.hiretrack.dto.request.UserRegistrationRequest;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.repository.UserRepository;
import jakarta.validation.Validator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates the first administrator from private startup configuration, without exposing a public role API. */
@Service
public class AdminBootstrapService {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;

    public AdminBootstrapService(UserRepository users, PasswordEncoder passwordEncoder, Validator validator) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    @Transactional
    public BootstrapResult bootstrap(String configuredEmail, String configuredFullName, String configuredPassword) {
        boolean emailConfigured = hasText(configuredEmail);
        boolean nameConfigured = hasText(configuredFullName);
        boolean passwordConfigured = hasText(configuredPassword);

        if (!emailConfigured && !nameConfigured && !passwordConfigured) {
            return BootstrapResult.NOT_CONFIGURED;
        }
        if (!emailConfigured || !nameConfigured || !passwordConfigured) {
            throw new IllegalStateException(
                    "Set BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_FULL_NAME, and BOOTSTRAP_ADMIN_PASSWORD together.");
        }

        String email = configuredEmail.trim();
        String fullName = configuredFullName.trim();
        UserRegistrationRequest candidate = new UserRegistrationRequest(fullName, email, configuredPassword, null);
        if (!validator.validate(candidate).isEmpty()) {
            throw new IllegalStateException(
                    "Bootstrap admin configuration is invalid. Check the email, full name, and password requirements.");
        }

        User existing = users.findByEmailIgnoreCase(email).orElse(null);
        if (existing != null) {
            if (existing.getRole() == UserRole.ADMIN) {
                return BootstrapResult.ALREADY_ADMIN;
            }
            throw new IllegalStateException(
                    "Bootstrap email already belongs to a non-admin account; no account changes were made.");
        }

        String passwordHash = passwordEncoder.encode(configuredPassword);
        users.save(new User(fullName, email, passwordHash, UserRole.ADMIN));
        return BootstrapResult.CREATED;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public enum BootstrapResult {
        NOT_CONFIGURED,
        CREATED,
        ALREADY_ADMIN
    }
}
