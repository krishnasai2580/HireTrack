package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import com.hiretrack.entity.StudentEmailOtpChallenge;
import com.hiretrack.entity.StudentProfile;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.OtpDeliveryUnavailableException;
import com.hiretrack.repository.StudentEmailOtpChallengeRepository;
import com.hiretrack.repository.StudentProfileRepository;
import com.hiretrack.service.StudentEmailOtpService;
import com.hiretrack.service.EmailDeliveryException;
import com.hiretrack.service.EmailSender;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;

class StudentEmailOtpServiceTests {
    private static final Long USER_ID = 42L;
    private static final String EMAIL = "personal@example.com";
    private static final String HMAC_SECRET = java.util.Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void sendsOnlyToRegisteredEmailAndVerifiesSingleUseCodeWithoutPersistingPlainOtp() throws Exception {
        Fixture fixture = new Fixture();
        fixture.service.sendCode(USER_ID);
        assertThat(fixture.mail.get().getTo()).containsExactly(EMAIL);
        assertThat(fixture.mail.get().getText()).contains("000123");
        assertThat(fixture.store).hasSize(1);
        assertThat(fixture.store.getFirst().getOtpVerifier()).hasSize(64).doesNotContain("000123");
        assertThat(fixture.service.verifyCode(USER_ID, "000123"))
                .isEqualTo(StudentEmailOtpService.VerificationOutcome.VERIFIED);
        assertThat(fixture.store.getFirst().getVerifiedAt()).isNotNull();
        assertThat(fixture.store.getFirst().getConsumedAt()).isNotNull();
        assertThat(fixture.service.verifyCode(USER_ID, "000123"))
                .isEqualTo(StudentEmailOtpService.VerificationOutcome.CONSUMED);
    }

    @Test
    void incorrectCodesCountTowardFiveAttemptLimit() {
        Fixture fixture = new Fixture();
        fixture.service.sendCode(USER_ID);
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(fixture.service.verifyCode(USER_ID, "999999"))
                    .isEqualTo(StudentEmailOtpService.VerificationOutcome.INCORRECT);
        }
        assertThat(fixture.store.getFirst().getAttemptCount()).isEqualTo(5);
        assertThat(fixture.service.verifyCode(USER_ID, "000123"))
                .isEqualTo(StudentEmailOtpService.VerificationOutcome.TOO_MANY_ATTEMPTS);
    }

    @Test
    void expiredCodeIsRejected() {
        Fixture fixture = new Fixture();
        fixture.service.sendCode(USER_ID);
        fixture.clock.advanceSeconds(301);
        assertThat(fixture.service.verifyCode(USER_ID, "000123"))
                .isEqualTo(StudentEmailOtpService.VerificationOutcome.EXPIRED);
    }

    @Test
    void resendCooldownAndHourlyAccountLimitAreEnforced() {
        Fixture cooldown = new Fixture();
        cooldown.service.sendCode(USER_ID);
        assertThatThrownBy(() -> cooldown.service.sendCode(USER_ID)).isInstanceOf(ConflictException.class);

        Fixture limited = new Fixture();
        for (int i = 0; i < StudentEmailOtpService.MAX_SENDS_PER_WINDOW; i++) {
            limited.service.sendCode(USER_ID);
            limited.clock.advanceSeconds(61);
        }
        assertThatThrownBy(() -> limited.service.sendCode(USER_ID)).isInstanceOf(ConflictException.class);
        assertThat(limited.store).hasSize(StudentEmailOtpService.MAX_SENDS_PER_WINDOW);
    }

    @Test
    void smtpFailureDoesNotPersistOrInvalidateChallenges() {
        Fixture fixture = new Fixture();
        fixture.failMail.set(true);
        assertThatThrownBy(() -> fixture.service.sendCode(USER_ID)).isInstanceOf(OtpDeliveryUnavailableException.class);
        assertThat(fixture.store).isEmpty();
    }

    @Test
    void missingSmtpCredentialsDoNotAttemptDeliveryOrPersistAChallenge() {
        Fixture fixture = new Fixture("");

        assertThatThrownBy(() -> fixture.service.sendCode(USER_ID)).isInstanceOf(OtpDeliveryUnavailableException.class);
        assertThat(fixture.mail.get()).isNull();
        assertThat(fixture.store).isEmpty();
    }

    @Test
    void changingRegisteredEmailMakesOldChallengeUnusable() {
        Fixture fixture = new Fixture();
        fixture.service.sendCode(USER_ID);
        setField(fixture.user, "email", "changed@example.com");
        assertThat(fixture.service.verifyCode(USER_ID, "000123"))
                .isEqualTo(StudentEmailOtpService.VerificationOutcome.NO_ACTIVE_CHALLENGE);
        assertThat(fixture.store.getFirst().getVerifiedAt()).isNull();
    }

    @Test
    void otpRequestValidationAllowsOnlySixDigitsAndRedactsItsStringRepresentation() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(new com.hiretrack.dto.request.StudentEmailOtpRequest("123456"))).isEmpty();
            var request = new com.hiretrack.dto.request.StudentEmailOtpRequest("bad");
            assertThat(validator.validate(request)).isNotEmpty();
            assertThat(request.toString()).doesNotContain("bad").contains("REDACTED");
        }
    }

    @Test
    void endpointsAreStudentOnlyAndServiceOperationsAreTransactional() throws Exception {
        assertThat(com.hiretrack.controller.StudentVerificationController.class
                .getMethod("send", org.springframework.security.oauth2.jwt.Jwt.class)
                .getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class).value())
                .isEqualTo("hasRole('STUDENT')");
        assertThat(com.hiretrack.controller.StudentVerificationController.class
                .getMethod("verify", org.springframework.security.oauth2.jwt.Jwt.class,
                        com.hiretrack.dto.request.StudentEmailOtpRequest.class)
                .getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class).value())
                .isEqualTo("hasRole('STUDENT')");
        assertThat(StudentEmailOtpService.class.getMethod("sendCode", Long.class)
                .isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class)).isTrue();
        assertThat(StudentEmailOtpService.class.getMethod("verifyCode", Long.class, String.class)
                .isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class)).isTrue();
    }

    private static void setField(Object instance, String name, Object value) {
        try {
            Field field = instance.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(instance, value);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static final class Fixture {
        final MutableClock clock = new MutableClock();
        final User user = new User("Student", EMAIL, "encoded", UserRole.STUDENT);
        final StudentProfile profile = new StudentProfile(user);
        final List<StudentEmailOtpChallenge> store = new ArrayList<>();
        final AtomicBoolean failMail = new AtomicBoolean();
        final AtomicRef<SimpleMailMessage> mail = new AtomicRef<>();
        final EmailSender sender = new EmailSender() {
            @Override public boolean isConfigured() { return true; }
            @Override public void send(String to, String subject, String text) {
                if (failMail.get()) throw new EmailDeliveryException();
                SimpleMailMessage sent = new SimpleMailMessage();
                sent.setTo(to); sent.setSubject(subject); sent.setText(text);
                mail.set(sent);
            }
        };
        final StudentProfileRepository profiles = fake(StudentProfileRepository.class,
                "lockByUserId", args -> Optional.of(profile));
        final StudentEmailOtpChallengeRepository challenges = (StudentEmailOtpChallengeRepository)
                Proxy.newProxyInstance(StudentEmailOtpChallengeRepository.class.getClassLoader(),
                        new Class<?>[]{StudentEmailOtpChallengeRepository.class}, (proxy, method, args) -> {
                            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
                            return switch (method.getName()) {
                                case "findFirstByStudentProfile_IdAndRegisteredEmailOrderByCreatedAtDescIdDesc" -> latest((Long) args[0], (String) args[1]);
                                case "countByStudentProfile_IdAndCreatedAtGreaterThanEqual" -> store.stream()
                                        .filter(c -> c.getCreatedAt() != null && !c.getCreatedAt().isBefore((LocalDateTime) args[1])).count();
                                case "consumeOlderActiveChallenges" -> {
                                    int before = (int) store.stream().filter(c -> c.getConsumedAt() == null).count();
                                    store.stream().filter(c -> c.getConsumedAt() == null).forEach(c -> c.invalidate((LocalDateTime) args[1]));
                                    yield before;
                                }
                                case "save" -> {
                                    StudentEmailOtpChallenge challenge = (StudentEmailOtpChallenge) args[0];
                                    setField(challenge, "createdAt", LocalDateTime.now(clock));
                                    setField(challenge, "id", (long) store.size() + 1);
                                    store.add(challenge);
                                    yield challenge;
                                }
                                default -> null;
                            };
                        });
        final StudentEmailOtpService service;

        Fixture() {
            this("test-mail-password");
        }

        Fixture(String mailPassword) {
            setField(profile, "id", 7L);
            EmailSender configuredSender = new EmailSender() {
                @Override public boolean isConfigured() { return mailPassword != null && !mailPassword.isBlank(); }
                @Override public void send(String to, String subject, String text) { sender.send(to, subject, text); }
            };
            service = new StudentEmailOtpService(profiles, challenges, configuredSender,
                    HMAC_SECRET, fixedRandom(), clock);
        }

        private Optional<StudentEmailOtpChallenge> latest(Long profileId, String email) {
            return store.stream().filter(c -> c.getStudentProfile().getId().equals(profileId)
                            && c.getRegisteredEmail().equalsIgnoreCase(email))
                    .max(java.util.Comparator.comparing(StudentEmailOtpChallenge::getCreatedAt)
                            .thenComparing(StudentEmailOtpChallenge::getId));
        }

        private static SecureRandom fixedRandom() {
            return new SecureRandom() {
                @Override public int nextInt(int bound) { return 123; }
            };
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, String methodName, Function<Object[], Object> handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
            return method.getName().equals(methodName) ? handler.apply(args) : null;
        });
    }

    private static Object objectMethod(Object proxy, String name, Object[] args) {
        return switch (name) {
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "test-proxy";
            default -> null;
        };
    }

    private static final class AtomicRef<T> {
        private T value;
        T get() { return value; }
        void set(T value) { this.value = value; }
    }

    private static final class MutableClock extends Clock {
        private Instant instant = Instant.parse("2026-12-16T00:00:00Z");
        void advanceSeconds(long seconds) { instant = instant.plusSeconds(seconds); }
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }
}
