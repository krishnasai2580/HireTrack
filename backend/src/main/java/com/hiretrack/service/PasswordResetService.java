package com.hiretrack.service;

import com.hiretrack.dto.request.NotificationRequest;
import com.hiretrack.dto.request.PasswordResetRequest;
import com.hiretrack.dto.response.PasswordResetRequestResponse;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.AdminPasswordResetRequest;
import com.hiretrack.entity.PasswordResetRequestStatus;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.repository.PasswordResetRequestRepository;
import com.hiretrack.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordResetService {
    private static final Logger LOGGER = LoggerFactory.getLogger(PasswordResetService.class);
    public static final Duration TEMPORARY_PASSWORD_LIFETIME = Duration.ofMinutes(15);
    public static final int MAX_EMAIL_REQUESTS_PER_HOUR = 3;
    public static final int MAX_IP_REQUESTS_PER_HOUR = 10;
    public static final String GENERIC_MESSAGE = "If an account matches that email, the request will be reviewed. If approved, a temporary password will be sent to the registered email.";
    private final UserRepository users;
    private final PasswordResetRequestRepository requests;
    private final NotificationService notifications;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender mailSender;
    private final PasswordResetRateLimiter rateLimiter;
    private final SecureRandom random;
    private final Clock clock;
    private final String hmacSecret;
    private final String mailUsername;
    private final String mailPassword;

    @Autowired
    public PasswordResetService(UserRepository users, PasswordResetRequestRepository requests,
            NotificationService notifications, PasswordEncoder passwordEncoder, JavaMailSender mailSender,
            PasswordResetRateLimiter rateLimiter,
            @Value("${app.password-reset.hmac-secret:}") String hmacSecret,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${spring.mail.password:}") String mailPassword) {
        this(users, requests, notifications, passwordEncoder, mailSender, rateLimiter,
                hmacSecret, mailUsername, mailPassword, new SecureRandom(), Clock.systemUTC());
    }

    public PasswordResetService(UserRepository users, PasswordResetRequestRepository requests,
            NotificationService notifications, PasswordEncoder passwordEncoder, JavaMailSender mailSender,
            PasswordResetRateLimiter rateLimiter, String hmacSecret, String mailUsername, String mailPassword,
            SecureRandom random, Clock clock) {
        this.users = users;
        this.requests = requests;
        this.notifications = notifications;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        this.rateLimiter = rateLimiter;
        this.hmacSecret = hmacSecret;
        this.mailUsername = mailUsername;
        this.mailPassword = mailPassword;
        this.random = random;
        this.clock = clock;
    }

    /** Public, enumeration-resistant endpoint. It creates a request only; credentials require Admin review. */
    @Transactional
    public PasswordResetRequestResponse requestReset(PasswordResetRequest request, String remoteAddress) {
        String email = request.email().trim().toLowerCase(java.util.Locale.ROOT);
        String emailKey;
        String sourceKey;
        try {
            emailKey = hmac("email\n" + email);
            sourceKey = hmac("ip\n" + normalizeAddress(remoteAddress));
        } catch (IllegalStateException notConfigured) {
            return genericResponse();
        }
        if (!rateLimiter.allow("email:" + emailKey, MAX_EMAIL_REQUESTS_PER_HOUR, Duration.ofHours(1))
                || !rateLimiter.allow("request-ip:" + sourceKey, MAX_IP_REQUESTS_PER_HOUR, Duration.ofHours(1))) {
            return genericResponse();
        }
        User account = users.findByEmailIgnoreCase(email)
                .filter(user -> user.getAccountStatus() == AccountStatus.ACTIVE).orElse(null);
        if (account == null) return genericResponse();
        User lockedAccount = users.lockById(account.getId()).orElse(null);
        if (lockedAccount == null || lockedAccount.getAccountStatus() != AccountStatus.ACTIVE
                || requests.existsByUser_IdAndStatus(lockedAccount.getId(), PasswordResetRequestStatus.PENDING)) {
            return genericResponse();
        }
        requests.saveAndFlush(new AdminPasswordResetRequest(lockedAccount));
        for (User admin : users.findAllByRoleAndAccountStatus(UserRole.ADMIN, AccountStatus.ACTIVE)) {
            notifications.create(new NotificationRequest(admin.getId(), "Password reset request",
                    "A password reset request is waiting for Admin review."));
        }
        return genericResponse();
    }

    public String generateTemporaryPassword() {
        byte[] entropy = new byte[32];
        random.nextBytes(entropy);
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(entropy);
        } finally {
            Arrays.fill(entropy, (byte) 0);
        }
    }

    /** Admin-only caller holds the request lock. SMTP failure occurs before any credential state is changed. */
    @Transactional
    public void issueTemporaryPassword(AdminPasswordResetRequest request, User admin, String rawPassword) {
        if (request == null || admin == null || admin.getRole() != UserRole.ADMIN
                || request.getStatus() != PasswordResetRequestStatus.PENDING) {
            throw new ConflictException("Only pending requests can receive a temporary password.");
        }
        if (rawPassword == null || rawPassword.isBlank() || rawPassword.length() < 12 || rawPassword.length() > 128) {
            throw new InvalidOperationException("Temporary passwords must be 12 to 128 characters.");
        }
        if (!mailConfigured()) {
            LOGGER.warn("Temporary password email was not sent because SMTP credentials are not configured.");
            throw new InvalidOperationException("Email delivery is unavailable. The request remains pending.");
        }
        User user = users.lockById(request.getUser().getId())
                .orElseThrow(() -> new InvalidOperationException("The account is no longer available."));
        if (user.getAccountStatus() != AccountStatus.ACTIVE || !user.getId().equals(request.getUser().getId())) {
            throw new InvalidOperationException("Temporary passwords can only be sent to an active registered account.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime expiry = now.plus(TEMPORARY_PASSWORD_LIFETIME);
        String encoded = passwordEncoder.encode(rawPassword);
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailUsername);
        message.setTo(user.getEmail());
        message.setSubject("Your HireTrack temporary password");
        message.setText("An administrator approved your HireTrack password reset request. Your temporary password is:\n\n"
                + rawPassword + "\n\nIt expires in 15 minutes. Sign in using your usual role-specific login page, then immediately choose a new password.\n"
                + "If you did not request this, contact HireTrack support.");
        try {
            mailSender.send(message);
        } catch (RuntimeException deliveryFailure) {
            LOGGER.warn("Temporary password email delivery failed ({}).", deliveryFailure.getClass().getSimpleName());
            throw new InvalidOperationException("Email delivery failed. The request remains pending.");
        }
        Long previousRequestId = user.getTemporaryPasswordRequestId();
        if (user.mustChangePassword() && previousRequestId != null && !previousRequestId.equals(request.getId())) {
            requests.lockById(previousRequestId).ifPresent(previous -> {
                previous.invalidateTemporaryCredential(now);
                requests.save(previous);
            });
        }
        user.issueTemporaryPassword(encoded, expiry, request.getId());
        request.approveWithTemporaryCredential(admin, expiry, now);
        users.save(user);
        requests.save(request);
    }

    @Transactional
    public void changeTemporaryPassword(Long userId, String newPassword) {
        if (newPassword == null || newPassword.isBlank() || newPassword.length() < 12 || newPassword.length() > 128) {
            throw new InvalidOperationException("Passwords must be 12 to 128 characters.");
        }
        User user = users.lockById(userId).orElseThrow(() -> new InvalidOperationException("The temporary password is invalid or expired."));
        LocalDateTime now = LocalDateTime.now(clock);
        if (!user.mustChangePassword() || user.getTemporaryPasswordExpiresAt() == null
                || !now.isBefore(user.getTemporaryPasswordExpiresAt()) || user.getTemporaryPasswordRequestId() == null) {
            throw new InvalidOperationException("The temporary password is invalid or expired.");
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new InvalidOperationException("Choose a new password that differs from the temporary password.");
        }
        AdminPasswordResetRequest resetRequest = requests.lockById(user.getTemporaryPasswordRequestId())
                .orElseThrow(() -> new InvalidOperationException("The temporary password is invalid or expired."));
        if (!resetRequest.getUser().getId().equals(user.getId())
                || resetRequest.getStatus() != PasswordResetRequestStatus.APPROVED
                || resetRequest.getTemporaryCredentialInvalidatedAt() != null
                || resetRequest.getTemporaryCredentialConsumedAt() != null
                || resetRequest.getTemporaryCredentialExpiresAt() == null
                || !now.isBefore(resetRequest.getTemporaryCredentialExpiresAt())) {
            throw new InvalidOperationException("The temporary password is invalid or expired.");
        }
        user.completeTemporaryPasswordChange(passwordEncoder.encode(newPassword));
        resetRequest.complete(now);
        users.save(user);
        requests.save(resetRequest);
    }

    private PasswordResetRequestResponse genericResponse() { return new PasswordResetRequestResponse(GENERIC_MESSAGE); }

    private boolean mailConfigured() {
        return mailSender != null && mailUsername != null && !mailUsername.isBlank()
                && mailPassword != null && !mailPassword.isBlank();
    }

    private String hmac(String value) {
        byte[] key = null;
        try {
            key = Base64.getDecoder().decode(hmacSecret == null ? "" : hmacSecret);
            if (key.length < 32) throw new IllegalArgumentException();
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Password reset is not configured.");
        } finally { if (key != null) Arrays.fill(key, (byte) 0); }
    }

    private static String normalizeAddress(String address) {
        return address == null || address.isBlank() ? "unknown" : address.trim();
    }
}
