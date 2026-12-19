package com.hiretrack.service;

import com.hiretrack.dto.request.AdminPasswordResetDecisionRequest;
import com.hiretrack.dto.request.AdminPasswordResetDecision;
import com.hiretrack.dto.response.TemporaryPasswordResponse;
import com.hiretrack.dto.response.AdminPagedResponse;
import com.hiretrack.dto.response.AdminPasswordResetRequestResponse;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.AdminPasswordResetRequest;
import com.hiretrack.entity.PasswordResetRequestStatus;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.PasswordResetRequestRepository;
import com.hiretrack.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminPasswordResetService {
    private static final int MAX_PAGE_SIZE = 100;
    private final PasswordResetRequestRepository requests;
    private final UserRepository users;
    private final PasswordResetService passwordResets;
    private final Clock clock;

    @Autowired
    public AdminPasswordResetService(PasswordResetRequestRepository requests, UserRepository users,
            PasswordResetService passwordResets) {
        this(requests, users, passwordResets, Clock.systemUTC());
    }

    public AdminPasswordResetService(PasswordResetRequestRepository requests, UserRepository users,
            PasswordResetService passwordResets, Clock clock) {
        this.requests = requests;
        this.users = users;
        this.passwordResets = passwordResets;
        this.clock = clock;
    }

    public AdminPagedResponse<AdminPasswordResetRequestResponse> pending(Pageable pageable) {
        return page(requests.findAllByStatus(PasswordResetRequestStatus.PENDING, normalize(pageable)));
    }

    public AdminPagedResponse<AdminPasswordResetRequestResponse> history(Pageable pageable) {
        return page(requests.findAll(normalize(pageable)));
    }

    public AdminPasswordResetRequestResponse detail(Long requestId) {
        return requests.findById(requestId).map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Password reset request not found."));
    }

    @Transactional
    public AdminPasswordResetRequestResponse decide(Long requestId, Long adminId,
            AdminPasswordResetDecisionRequest decision) {
        User admin = users.findById(adminId)
                .filter(user -> user.getRole() == UserRole.ADMIN && user.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Administrator account not found."));
        AdminPasswordResetRequest request = requests.lockById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Password reset request not found."));
        if (request.getStatus() != PasswordResetRequestStatus.PENDING) {
            throw new ConflictException("Only pending password reset requests can be reviewed.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (decision.decision() == AdminPasswordResetDecision.REJECT) {
            if (decision.reason() == null || decision.reason().isBlank()) {
                throw new InvalidOperationException("A reason is required when rejecting a request.");
            }
            request.reject(admin, decision.reason(), now);
        } else {
            throw new InvalidOperationException("Approval requires sending a temporary password.");
        }
        return toResponse(requests.save(request));
    }

    public TemporaryPasswordResponse generateTemporaryPassword() {
        return new TemporaryPasswordResponse(passwordResets.generateTemporaryPassword());
    }

    @Transactional
    public AdminPasswordResetRequestResponse sendTemporaryPassword(Long requestId, Long adminId, String temporaryPassword) {
        User admin = users.findById(adminId)
                .filter(user -> user.getRole() == UserRole.ADMIN && user.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Administrator account not found."));
        AdminPasswordResetRequest request = requests.lockById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Password reset request not found."));
        if (request.getStatus() != PasswordResetRequestStatus.PENDING) {
            throw new ConflictException("Only pending password reset requests can receive a temporary password.");
        }
        if (request.getUser().getAccountStatus() != AccountStatus.ACTIVE) {
            throw new ConflictException("Password reset requests can only be approved for active accounts.");
        }
        passwordResets.issueTemporaryPassword(request, admin, temporaryPassword);
        return toResponse(requests.save(request));
    }

    private Pageable normalize(Pageable pageable) {
        int page = Math.max(0, pageable.getPageNumber());
        int size = Math.max(1, Math.min(pageable.getPageSize(), MAX_PAGE_SIZE));
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "requestedAt"));
    }

    private AdminPagedResponse<AdminPasswordResetRequestResponse> page(Page<AdminPasswordResetRequest> page) {
        return new AdminPagedResponse<>(page.getContent().stream().map(this::toResponse).toList(), page.getNumber(),
                page.getSize(), page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast());
    }

    private AdminPasswordResetRequestResponse toResponse(AdminPasswordResetRequest request) {
        User user = request.getUser();
        return new AdminPasswordResetRequestResponse(request.getId(), user.getId(), user.getFullName(), user.getEmail(),
                user.getRole(), user.getAccountStatus(), request.getStatus(), request.getRequestedAt(),
                request.getReviewer() == null ? null : request.getReviewer().getId(), request.getReviewedAt(),
                request.getReviewReason(), request.getCompletedAt(), request.getTemporaryCredentialExpiresAt(),
                request.getTemporaryCredentialConsumedAt(), request.getTemporaryCredentialInvalidatedAt());
    }
}
