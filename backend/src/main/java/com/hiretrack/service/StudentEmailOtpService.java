package com.hiretrack.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.hiretrack.entity.StudentEmailOtpChallenge;
import com.hiretrack.entity.StudentProfile;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.OtpDeliveryUnavailableException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.StudentEmailOtpChallengeRepository;
import com.hiretrack.repository.StudentProfileRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class StudentEmailOtpService {
    private static final Logger LOGGER = LoggerFactory.getLogger(StudentEmailOtpService.class);
    public static final Duration OTP_LIFETIME = Duration.ofMinutes(5);
    public static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    public static final Duration SEND_WINDOW = Duration.ofHours(1);
    public static final int MAX_SENDS_PER_WINDOW = 5;
    public static final int MAX_ATTEMPTS = 5;

    private final StudentProfileRepository profiles;
    private final StudentEmailOtpChallengeRepository challenges;
    private final JavaMailSender mailSender;
    private final SecureRandom random;
    private final Clock clock;
    private final String hmacSecret;
    private final String mailUsername;
    private final String mailPassword;

    @Autowired
    public StudentEmailOtpService(StudentProfileRepository profiles,
            StudentEmailOtpChallengeRepository challenges, JavaMailSender mailSender,
            @Value("${app.otp.hmac-secret:}") String hmacSecret,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${spring.mail.password:}") String mailPassword) {
        this(profiles, challenges, mailSender, hmacSecret, mailUsername, mailPassword,
                new SecureRandom(), Clock.systemUTC());
    }

    public StudentEmailOtpService(StudentProfileRepository profiles, StudentEmailOtpChallengeRepository challenges,
            JavaMailSender mailSender, String hmacSecret, String mailUsername, String mailPassword,
            SecureRandom random, Clock clock) {
        this.profiles = profiles;
        this.challenges = challenges;
        this.mailSender = mailSender;
        this.hmacSecret = hmacSecret;
        this.mailUsername = mailUsername;
        this.mailPassword = mailPassword;
        this.random = random;
        this.clock = clock;
    }

    @Transactional
    public LocalDateTime sendCode(Long authenticatedUserId) {
        LocalDateTime now = now();
        StudentProfile profile = profiles.lockByUserId(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        String email = registeredEmail(profile);
        var latest = challenges.findFirstByStudentProfile_IdAndRegisteredEmailOrderByCreatedAtDescIdDesc(
                profile.getId(), email);
        if (latest.isPresent() && latest.get().getCreatedAt() != null
                && latest.get().getCreatedAt().plus(RESEND_COOLDOWN).isAfter(now)) {
            throw new ConflictException("Please wait before requesting another verification code.");
        }
        if (challenges.countByStudentProfile_IdAndCreatedAtGreaterThanEqual(profile.getId(), now.minus(SEND_WINDOW))
                >= MAX_SENDS_PER_WINDOW) {
            throw new ConflictException("The verification code request limit has been reached. Try again later.");
        }
        requireMailConfiguration();
        String otp = String.format("%06d", random.nextInt(1_000_000));
        LocalDateTime expiresAt = now.plus(OTP_LIFETIME);
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailUsername);
        message.setTo(email);
        message.setSubject("HireTrack email verification code");
        message.setText("Your HireTrack email verification code is " + otp
                + ". It expires in five minutes. If you did not request this code, you can ignore this message.");
        try {
            mailSender.send(message);
        } catch (MailException | IllegalStateException exception) {
            LOGGER.warn("Student email OTP delivery failed ({}).", exception.getClass().getSimpleName());
            // No challenge has been persisted or invalidated when delivery fails.
            throw new OtpDeliveryUnavailableException();
        }
        challenges.consumeOlderActiveChallenges(profile.getId(), now);
        challenges.save(new StudentEmailOtpChallenge(profile, verifier(authenticatedUserId, email, otp), now, expiresAt));
        return expiresAt;
    }

    @Transactional
    public VerificationOutcome verifyCode(Long authenticatedUserId, String otp) {
        LocalDateTime now = now();
        StudentProfile profile = profiles.lockByUserId(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        String email = registeredEmail(profile);
        StudentEmailOtpChallenge challenge = challenges
                .findFirstByStudentProfile_IdAndRegisteredEmailOrderByCreatedAtDescIdDesc(profile.getId(), email)
                .orElse(null);
        if (challenge == null) return VerificationOutcome.NO_ACTIVE_CHALLENGE;
        if (challenge.getConsumedAt() != null || challenge.getVerifiedAt() != null) {
            return VerificationOutcome.CONSUMED;
        }
        if (!now.isBefore(challenge.getExpiresAt())) return VerificationOutcome.EXPIRED;
        if (challenge.getAttemptCount() >= MAX_ATTEMPTS) return VerificationOutcome.TOO_MANY_ATTEMPTS;

        byte[] expected;
        byte[] supplied;
        try {
            expected = HexFormat.of().parseHex(challenge.getOtpVerifier());
            supplied = HexFormat.of().parseHex(verifier(authenticatedUserId, email, otp));
        } catch (IllegalArgumentException exception) {
            challenge.recordFailedAttempt(now);
            return VerificationOutcome.INCORRECT;
        }
        if (!MessageDigest.isEqual(expected, supplied)) {
            challenge.recordFailedAttempt(now);
            return VerificationOutcome.INCORRECT;
        }
        challenge.markVerified(now);
        return VerificationOutcome.VERIFIED;
    }

    @Transactional(readOnly = true)
    public java.util.Optional<LocalDateTime> verifiedAtForCurrentRegisteredEmail(Long authenticatedUserId) {
        StudentProfile profile = profiles.findByUser_Id(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        String email = registeredEmail(profile);
        return challenges.findFirstByStudentProfile_IdAndRegisteredEmailAndVerifiedAtIsNotNullOrderByVerifiedAtDescIdDesc(
                profile.getId(), email).map(StudentEmailOtpChallenge::getVerifiedAt);
    }

    private void requireMailConfiguration() {
        if (mailSender == null || mailUsername == null || mailUsername.isBlank()
                || mailPassword == null || mailPassword.isBlank()) {
            LOGGER.warn("Student email OTP delivery is unavailable because SMTP credentials are not configured.");
            throw new OtpDeliveryUnavailableException();
        }
    }

    private String registeredEmail(StudentProfile profile) {
        String email = profile.getUser() == null ? null : profile.getUser().getEmail();
        if (email == null || email.isBlank()) throw new ResourceNotFoundException("Registered student email is unavailable.");
        return email;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private String verifier(Long userId, String email, String otp) {
        byte[] key = null;
        try {
            key = Base64.getDecoder().decode(hmacSecret == null ? "" : hmacSecret);
            if (key.length < 32) throw new IllegalArgumentException();
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] input = (userId + "\n" + email.toLowerCase(java.util.Locale.ROOT) + "\n" + otp)
                    .getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(mac.doFinal(input));
        } catch (Exception exception) {
            throw new OtpDeliveryUnavailableException();
        } finally {
            if (key != null) java.util.Arrays.fill(key, (byte) 0);
        }
    }

    public enum VerificationOutcome {
        VERIFIED, INCORRECT, EXPIRED, CONSUMED, TOO_MANY_ATTEMPTS, NO_ACTIVE_CHALLENGE
    }
}
