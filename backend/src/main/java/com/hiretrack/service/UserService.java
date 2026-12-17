package com.hiretrack.service;

import com.hiretrack.dto.request.UserRegistrationRequest;
import com.hiretrack.dto.response.UserResponse;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.PasswordEncodingUnavailableException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.UserRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final UserRepository users;
    private final ObjectProvider<PasswordEncoder> passwordEncoders;

    public UserService(UserRepository users, ObjectProvider<PasswordEncoder> passwordEncoders) {
        this.users = users;
        this.passwordEncoders = passwordEncoders;
    }

    @Transactional
    public UserResponse register(UserRegistrationRequest request) {
        if (users.existsByEmailIgnoreCase(request.email().trim())) {
            throw new ConflictException("An account with this email already exists.");
        }
        PasswordEncoder encoder = passwordEncoders.getIfAvailable();
        if (encoder == null) {
            throw new PasswordEncodingUnavailableException();
        }
        User user = new User(request.fullName().trim(), request.email().trim(),
                encoder.encode(request.password()), UserRole.STUDENT);
        user.updateContact(request.fullName().trim(), request.phone());
        return toResponse(users.save(user));
    }

    @Transactional(readOnly = true)
    public UserResponse getById(Long id) {
        return toResponse(users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found: " + id)));
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(),
                user.getRole(), user.getAccountStatus());
    }
}