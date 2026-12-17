package com.hiretrack.service;

import com.hiretrack.dto.request.PasswordResetCompletionRequest;
import com.hiretrack.dto.request.PasswordResetRequest;
import com.hiretrack.dto.response.PasswordResetRequestResponse;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.PasswordResetToken;
import com.hiretrack.entity.User;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.repository.PasswordResetTokenRepository;
import com.hiretrack.repository.UserRepository;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class PasswordResetService {
    private static final Logger LOGGER = LoggerFactory.getLogger(PasswordResetService.class);
    public static final Duration TOKEN_LIFETIME = Duration.ofMinutes(15);
    public static final int MAX_TOKEN_ATTEMPTS = 5;
    public static final int MAX_EMAIL_REQUESTS_PER_HOUR = 3;
    public static final int MAX_IP_REQUESTS_PER_HOUR = 10;
    public static final int MAX_IP_TOKEN_ATTEMPTS_PER_HOUR = 20;
    public static final String GENERIC_MESSAGE = "If an account matches that email, password reset instructions will be sent.";
    private static final String PASSWORD_RESET_LINK_INVALID = "This reset link is invalid or has already been used.";
    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender mailSender;
    private final PasswordResetRateLimiter rateLimiter;
    private final SecureRandom random;
    private final Clock clock;
    private final String hmacSecret;
    private final String mailUsername;
    private final String mailPassword;
    private final String frontendBaseUrl;

    @Autowired
    public PasswordResetService(UserRepository users, PasswordResetTokenRepository tokens, PasswordEncoder passwordEncoder,
            JavaMailSender mailSender, PasswordResetRateLimiter rateLimiter,
            @Value("${app.password-reset.hmac-secret:}") String hmacSecret,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${spring.mail.password:}") String mailPassword,
            @Value("${hiretrack.frontend-base-url:http://localhost:5173}") String frontendBaseUrl) {
        this(users, tokens, passwordEncoder, mailSender, rateLimiter, hmacSecret, mailUsername, mailPassword,
                frontendBaseUrl, new SecureRandom(), Clock.systemUTC());
    }

    public PasswordResetService(UserRepository users, PasswordResetTokenRepository tokens, PasswordEncoder passwordEncoder,
            JavaMailSender mailSender, PasswordResetRateLimiter rateLimiter, String hmacSecret,
            String mailUsername, String mailPassword, String frontendBaseUrl, SecureRandom random, Clock clock) {
        this.users = users; this.tokens = tokens; this.passwordEncoder = passwordEncoder; this.mailSender = mailSender;
        this.rateLimiter = rateLimiter; this.hmacSecret = hmacSecret; this.mailUsername = mailUsername;
        this.mailPassword = mailPassword; this.frontendBaseUrl = frontendBaseUrl; this.random = random; this.clock = clock;
    }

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

        User user = users.findByEmailIgnoreCase(email).filter(account -> account.getAccountStatus() == AccountStatus.ACTIVE)
                .orElse(null);
        if (user == null) return genericResponse();
        if (!mailConfigured()) {
            LOGGER.warn("Password-reset email was not sent because SMTP credentials are not configured.");
            return genericResponse();
        }

        byte[] entropy = new byte[32];
        random.nextBytes(entropy);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(entropy);
        Arrays.fill(entropy, (byte) 0);
        LocalDateTime now = LocalDateTime.now(clock);
        PasswordResetToken token = tokens.saveAndFlush(
                new PasswordResetToken(user, hmac("token\n" + rawToken), now.plus(TOKEN_LIFETIME)));
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailUsername);
        message.setTo(user.getEmail());
        message.setSubject("Reset your HireTrack password");
        message.setText("A password reset was requested for your HireTrack account. Use this link within 15 minutes:\n\n"
                + resetLink(rawToken) + "\n\nIf you did not request this, you can ignore this email.");
        try {
            mailSender.send(message);
        } catch (MailException | IllegalStateException deliveryFailure) {
            LOGGER.warn("Password-reset email delivery failed ({}).", deliveryFailure.getClass().getSimpleName());
            // Retain an audit row, but make the failed-delivery challenge unusable in this transaction.
            token.consume(now);
            tokens.save(token);
            return genericResponse();
        }
        return genericResponse();
    }

    @Transactional
    public void completeReset(PasswordResetCompletionRequest request, String remoteAddress) {
        String sourceKey;
        String tokenHash;
        try {
            sourceKey = hmac("ip\n" + normalizeAddress(remoteAddress));
            tokenHash = hmac("token\n" + request.token());
        } catch (IllegalStateException notConfigured) {
            throw new InvalidOperationException("Password reset is temporarily unavailable.");
        }
        if (!rateLimiter.allow("token-ip:" + sourceKey, MAX_IP_TOKEN_ATTEMPTS_PER_HOUR, Duration.ofHours(1))) {
            throw new InvalidOperationException(PASSWORD_RESET_LINK_INVALID);
        }
        if (!rateLimiter.allow("token:" + tokenHash, MAX_TOKEN_ATTEMPTS, TOKEN_LIFETIME)) {
            throw new InvalidOperationException(PASSWORD_RESET_LINK_INVALID);
        }
        PasswordResetToken tokenPreview = tokens.findByTokenHash(tokenHash).orElseThrow(
                () -> new InvalidOperationException(PASSWORD_RESET_LINK_INVALID));
        Long accountId = tokenPreview.getUser().getId();
        users.lockById(accountId).orElseThrow(() -> new InvalidOperationException(PASSWORD_RESET_LINK_INVALID));
        PasswordResetToken token = tokens.lockByTokenHash(tokenHash).orElseThrow(
                () -> new InvalidOperationException(PASSWORD_RESET_LINK_INVALID));
        LocalDateTime now = LocalDateTime.now(clock);
        if (token.getConsumedAt() != null) throw new InvalidOperationException(PASSWORD_RESET_LINK_INVALID);
        if (!now.isBefore(token.getExpiresAt())) throw new ConflictException("This reset link has expired. Request a new one.");
        if (token.getAttemptCount() >= MAX_TOKEN_ATTEMPTS) throw new InvalidOperationException(PASSWORD_RESET_LINK_INVALID);

        User user = token.getUser();
        user.replacePasswordHash(passwordEncoder.encode(request.newPassword()));
        token.recordAttempt();
        token.consume(now);
        tokens.consumeAllForUser(user.getId(), now);
        users.save(user);
    }

    private PasswordResetRequestResponse genericResponse() { return new PasswordResetRequestResponse(GENERIC_MESSAGE); }

    private boolean mailConfigured() {
        return mailSender != null && mailUsername != null && !mailUsername.isBlank()
                && mailPassword != null && !mailPassword.isBlank();
    }

    private String resetLink(String rawToken) {
        String base = frontendBaseUrl == null ? "" : frontendBaseUrl.trim().replaceAll("/+$", "");
        if (!(base.startsWith("https://") || base.startsWith("http://localhost") || base.startsWith("http://127.0.0.1"))) {
            base = "http://localhost:5173";
        }
        return base + "/?reset-password#token=" + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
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
