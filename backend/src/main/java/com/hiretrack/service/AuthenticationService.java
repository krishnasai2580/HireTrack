package com.hiretrack.service;

import com.hiretrack.dto.request.LoginRequest;
import com.hiretrack.dto.response.LoginResponse;
import com.hiretrack.dto.response.UserResponse;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.User;
import com.hiretrack.exception.InvalidCredentialsException;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.security.JwtTokenService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthenticationService {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService tokens;

    public AuthenticationService(UserRepository users, PasswordEncoder passwordEncoder, JwtTokenService tokens) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = users.findByEmailIgnoreCase(request.email().trim()).orElseThrow(InvalidCredentialsException::new);
        if (user.getAccountStatus() != AccountStatus.ACTIVE || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        UserResponse safeUser = new UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(),
                user.getRole(), user.getAccountStatus());
        return new LoginResponse(tokens.createAccessToken(user), "Bearer", tokens.getExpirationSeconds(), safeUser);
    }
}