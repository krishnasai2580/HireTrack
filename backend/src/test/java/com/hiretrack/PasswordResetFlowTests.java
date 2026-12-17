package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hiretrack.dto.request.LoginRequest;
import com.hiretrack.dto.request.PasswordResetCompletionRequest;
import com.hiretrack.dto.request.PasswordResetRequest;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.PasswordResetToken;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.repository.PasswordResetTokenRepository;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.security.JwtTokenService;
import com.hiretrack.service.AuthenticationService;
import com.hiretrack.service.PasswordResetRateLimiter;
import com.hiretrack.service.PasswordResetService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class PasswordResetFlowTests {
    private static final byte[] HMAC_KEY = new byte[32];
    private static final String HMAC_SECRET = Base64.getEncoder().encodeToString(HMAC_KEY);
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    @Test
    void registeredAndUnregisteredEmailsReceiveTheSameGenericResponse() throws Exception {
        User account = user(1, UserRole.STUDENT);
        Fixture f = new Fixture(account);
        var known = f.service.requestReset(new PasswordResetRequest(account.getEmail()), "127.0.0.1");
        var unknown = f.service.requestReset(new PasswordResetRequest("missing@example.test"), "127.0.0.1");
        assertThat(known).isEqualTo(unknown);
        assertThat(known.message()).doesNotContain(account.getEmail());
        assertThat(f.persisted.get()).isNotNull();
        assertThat(f.mail.get().getText()).contains("#token=");
        assertThat(f.mail.get().getText()).contains("http://localhost:5173/?reset-password#token=")
                .doesNotContain("?token=");
        String raw = f.mail.get().getText().split("#token=")[1].split("\\s")[0];
        assertThat(raw).hasSize(43);
        assertThat(f.persisted.get().getTokenHash()).isNotEqualTo(raw).hasSize(64);
    }

    @Test
    void resetUsesBcryptInvalidatesTokenAndAllowsTheExistingLoginFlowForEveryRole() throws Exception {
        for (UserRole role : UserRole.values()) {
            User account = user(role.ordinal() + 10L, role);
            Fixture f = new Fixture(account);
            f.service.requestReset(new PasswordResetRequest(account.getEmail()), "127.0.0.1");
            String raw = f.rawToken();
            f.service.completeReset(new PasswordResetCompletionRequest(raw, "A-new-long-password-123"), "127.0.0.1");
            assertThat(f.lockedTokenLookups.get()).isEqualTo(1);
            assertThat(f.encoder.matches("A-new-long-password-123", account.getPasswordHash())).isTrue();
            assertThat(f.encoder.matches("old-password-value", account.getPasswordHash())).isFalse();
            assertThat(f.persisted.get().getConsumedAt()).isNotNull();
            assertThatThrownBy(() -> f.service.completeReset(new PasswordResetCompletionRequest(raw, "Another-long-password-123"), "127.0.0.1"))
                    .isInstanceOf(InvalidOperationException.class);

            JwtEncoder jwtEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(HMAC_KEY, "HmacSHA256")));
            AuthenticationService auth = new AuthenticationService(f.users, f.encoder, new JwtTokenService(jwtEncoder, 900_000));
            assertThat(auth.login(new LoginRequest(account.getEmail(), "A-new-long-password-123")).user().role()).isEqualTo(role);
        }
    }

    @Test
    void expiredAndUnknownTokensAreRejectedWithoutChangingPassword() throws Exception {
        User account = user(20, UserRole.ADMIN);
        Fixture f = new Fixture(account);
        f.service.requestReset(new PasswordResetRequest(account.getEmail()), "127.0.0.1");
        String expired = f.rawToken();
        Fixture later = f.withClock(Clock.fixed(NOW.plus(Duration.ofMinutes(16)), ZoneOffset.UTC));
        later.persisted.set(f.persisted.get()); later.usersAccount.set(account);
        assertThatThrownBy(() -> later.service.completeReset(new PasswordResetCompletionRequest(expired, "A-new-long-password-123"), "127.0.0.1"))
                .isInstanceOf(ConflictException.class).hasMessageContaining("expired");
        assertThatThrownBy(() -> f.service.completeReset(new PasswordResetCompletionRequest("A".repeat(43), "A-new-long-password-123"), "127.0.0.1"))
                .isInstanceOf(InvalidOperationException.class);
        assertThat(f.encoder.matches("old-password-value", account.getPasswordHash())).isTrue();
    }

    @Test
    void requestAndCompletionRateLimitsAreApplied() throws Exception {
        User account = user(30, UserRole.RECRUITER);
        Fixture f = new Fixture(account);
        for (int i = 0; i < PasswordResetService.MAX_EMAIL_REQUESTS_PER_HOUR + 2; i++) {
            assertThat(f.service.requestReset(new PasswordResetRequest(account.getEmail()), "10.0.0.1").message())
                    .isEqualTo(PasswordResetService.GENERIC_MESSAGE);
        }
        assertThat(f.mailsSent.get()).isEqualTo(PasswordResetService.MAX_EMAIL_REQUESTS_PER_HOUR);

        Fixture attempts = new Fixture(account);
        attempts.service.requestReset(new PasswordResetRequest(account.getEmail()), "10.0.0.2");
        for (int i = 0; i < PasswordResetService.MAX_IP_TOKEN_ATTEMPTS_PER_HOUR + 1; i++) {
            assertThatThrownBy(() -> attempts.service.completeReset(new PasswordResetCompletionRequest("Z".repeat(43), "A-new-long-password-123"), "10.0.0.2"))
                    .isInstanceOf(InvalidOperationException.class);
        }
        assertThat(attempts.limiter.allow("token-ip:manual-check", 1, Duration.ofHours(1))).isTrue();
    }

    @Test
    void aSingleResetTokenIsRateLimitedAfterFiveAttempts() throws Exception {
        PasswordResetRateLimiter limiter = new PasswordResetRateLimiter(Clock.fixed(NOW, ZoneOffset.UTC));
        for (int i = 0; i < PasswordResetService.MAX_TOKEN_ATTEMPTS; i++) {
            assertThat(limiter.allow("token:keyed-digest", PasswordResetService.MAX_TOKEN_ATTEMPTS,
                    PasswordResetService.TOKEN_LIFETIME)).isTrue();
        }
        assertThat(limiter.allow("token:keyed-digest", PasswordResetService.MAX_TOKEN_ATTEMPTS,
                PasswordResetService.TOKEN_LIFETIME)).isFalse();
    }

    @Test
    void mailFailureReturnsGenericResponseAndPersistsNoUsableToken() throws Exception {
        User account = user(40, UserRole.STUDENT);
        Fixture f = new Fixture(account, true, Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(f.service.requestReset(new PasswordResetRequest(account.getEmail()), "127.0.0.1").message())
                .isEqualTo(PasswordResetService.GENERIC_MESSAGE);
        assertThat(f.persisted.get()).isNotNull();
        assertThat(f.persisted.get().getConsumedAt()).isNotNull();
        assertThat(f.mailsSent.get()).isEqualTo(1);
    }

    @Test
    void missingSmtpCredentialsKeepGenericResponseAndDoNotAttemptDelivery() throws Exception {
        User account = user(41, UserRole.STUDENT);
        Fixture f = new Fixture(account, false, Clock.fixed(NOW, ZoneOffset.UTC), "", "");

        assertThat(f.service.requestReset(new PasswordResetRequest(account.getEmail()), "127.0.0.1").message())
                .isEqualTo(PasswordResetService.GENERIC_MESSAGE);
        assertThat(f.mailsSent.get()).isZero();
        assertThat(f.persisted.get()).isNull();
    }

    @Test
    void completionValidationDoesNotEchoSubmittedTokenOrPassword() {
        PasswordResetCompletionRequest request = new PasswordResetCompletionRequest("T".repeat(43), "very-secret-password");
        assertThat(request.toString()).doesNotContain("very-secret-password").doesNotContain("T".repeat(43));
    }

    private static User user(long id, UserRole role) throws Exception {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        User user = new User("Test Account", role.name().toLowerCase() + "@example.test", encoder.encode("old-password-value"), role);
        setId(user, id); return user;
    }
    private static void setId(Object object, long id) throws Exception {
        Field field = object.getClass().getDeclaredField("id"); field.setAccessible(true); field.set(object, id);
    }

    private static final class Fixture {
        final AtomicReference<PasswordResetToken> persisted = new AtomicReference<>();
        final AtomicReference<SimpleMailMessage> mail = new AtomicReference<>();
        final AtomicReference<User> usersAccount = new AtomicReference<>();
        final AtomicReference<Integer> mailsSent = new AtomicReference<>(0);
        final AtomicInteger lockedTokenLookups = new AtomicInteger();
        final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        final PasswordResetRateLimiter limiter = new PasswordResetRateLimiter(Clock.fixed(NOW, ZoneOffset.UTC));
        final UserRepository users;
        final PasswordResetTokenRepository tokens;
        final PasswordResetService service;

        Fixture(User user) { this(user, false, Clock.fixed(NOW, ZoneOffset.UTC)); }
        Fixture(User user, boolean failMail, Clock clock) {
            this(user, failMail, clock, "sender@example.test", "test-mail-password");
        }
        Fixture(User user, boolean failMail, Clock clock, String mailUsername, String mailPassword) {
            usersAccount.set(user);
            users = proxy(UserRepository.class, Map.of(
                    "findByEmailIgnoreCase", a -> Optional.ofNullable(usersAccount.get()).filter(u -> u.getEmail().equalsIgnoreCase((String)a[0])),
                    "lockById", a -> Optional.ofNullable(usersAccount.get()).filter(u -> u.getId().equals(a[0])),
                    "save", a -> a[0]));
            tokens = proxy(PasswordResetTokenRepository.class, Map.of(
                    "saveAndFlush", a -> { persisted.set((PasswordResetToken)a[0]); return a[0]; },
                    "save", a -> { persisted.set((PasswordResetToken)a[0]); return a[0]; },
                    "findByTokenHash", a -> Optional.ofNullable(persisted.get()).filter(t -> t.getTokenHash().equals(a[0])),
                    "lockByTokenHash", a -> {
                        lockedTokenLookups.incrementAndGet();
                        return Optional.ofNullable(persisted.get()).filter(t -> t.getTokenHash().equals(a[0]));
                    },
                    "consumeAllForUser", a -> 1));
            JavaMailSender sender = proxy(JavaMailSender.class, Map.of("send", a -> {
                mailsSent.set(mailsSent.get() + 1);
                if (failMail) throw new MailSendException("simulated delivery failure");
                mail.set((SimpleMailMessage)a[0]); return null;
            }));
            service = new PasswordResetService(users, tokens, encoder, sender, limiter, HMAC_SECRET,
                    mailUsername, mailPassword, "http://localhost:5173", new java.security.SecureRandom(), clock);
        }
        Fixture withClock(Clock clock) { return new Fixture(null, false, clock); }
        String rawToken() { return mail.get().getText().split("#token=")[1].split("\\s")[0]; }
    }

    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, Map<String, java.util.function.Function<Object[], Object>> answers) {
        return (T)Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p,m,a) -> {
            if (m.getDeclaringClass() == Object.class) return switch(m.getName()) { case "hashCode" -> System.identityHashCode(p); case "equals" -> p == a[0]; default -> "fake"; };
            var answer = answers.get(m.getName()); if (answer != null) return answer.apply(a);
            if (m.getReturnType() == boolean.class) return false; if (m.getReturnType() == long.class) return 0L; if (m.getReturnType() == int.class) return 0; return null;
        });
    }
}
