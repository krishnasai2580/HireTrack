package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hiretrack.dto.request.AdminPasswordResetDecision;
import com.hiretrack.dto.request.AdminPasswordResetDecisionRequest;
import com.hiretrack.dto.request.AdminTemporaryPasswordRequest;
import com.hiretrack.dto.request.LoginRequest;
import com.hiretrack.dto.request.PasswordResetRequest;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.AdminPasswordResetRequest;
import com.hiretrack.entity.PasswordResetRequestStatus;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.repository.NotificationRepository;
import com.hiretrack.repository.PasswordResetRequestRepository;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.security.JwtTokenService;
import com.hiretrack.service.AdminPasswordResetService;
import com.hiretrack.service.AuthenticationService;
import com.hiretrack.service.NotificationService;
import com.hiretrack.service.PasswordResetRateLimiter;
import com.hiretrack.service.PasswordResetService;
import com.hiretrack.service.EmailDeliveryException;
import com.hiretrack.service.EmailSender;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class PasswordResetFlowTests {
    private static final byte[] HMAC_KEY = new byte[32];
    private static final String HMAC_SECRET = Base64.getEncoder().encodeToString(HMAC_KEY);
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    @Test
    void publicRequestIsGenericAndDoesNotSendCredential() throws Exception {
        Fixture f = new Fixture(user(1, UserRole.STUDENT));
        var known = f.service.requestReset(new PasswordResetRequest(f.account.getEmail()), "127.0.0.1");
        var unknown = f.service.requestReset(new PasswordResetRequest("missing@example.test"), "127.0.0.1");
        assertThat(known).isEqualTo(unknown);
        assertThat(known.message()).doesNotContain(f.account.getEmail());
        assertThat(f.request.get()).isNotNull().extracting(AdminPasswordResetRequest::getStatus)
                .isEqualTo(PasswordResetRequestStatus.PENDING);
        assertThat(f.mail.get()).isNull();
        assertThat(f.notificationCreates.get()).isEqualTo(1);
    }

    @Test
    void generatedTemporaryPasswordIsSecureHashedMailedToRegisteredEmailAndCompletesOnlyAfterChange() throws Exception {
        for (UserRole role : UserRole.values()) {
            Fixture f = new Fixture(user(role.ordinal() + 10L, role));
            f.createPendingRequest();
            String temporary = f.service.generateTemporaryPassword();
            assertThat(temporary).hasSize(43).doesNotContain("=");
            assertThat(f.service.generateTemporaryPassword()).isNotEqualTo(temporary);
            var approved = f.adminService.sendTemporaryPassword(f.request.get().getId(), f.admin.getId(), temporary);
            assertThat(approved.status()).isEqualTo(PasswordResetRequestStatus.APPROVED);
            assertThat(f.mail.get().getTo()).containsExactly(f.account.getEmail());
            assertThat(f.mail.get().getText()).contains(temporary).contains("15 minutes");
            assertThat(f.encoder.matches(temporary, f.account.getPasswordHash())).isTrue();
            assertThat(f.account.mustChangePassword()).isTrue();
            assertThat(f.account.getTemporaryPasswordExpiresAt()).isEqualTo(f.now().plusMinutes(15));
            assertThat(f.account.getTemporaryPasswordRequestId()).isEqualTo(f.request.get().getId());

            AuthenticationService auth = f.authentication();
            var temporaryLogin = auth.login(new LoginRequest(f.account.getEmail(), temporary));
            assertThat(temporaryLogin.mustChangePassword()).isTrue();
            assertThat(temporaryLogin.accessToken()).isNotBlank();

            f.service.changeTemporaryPassword(f.account.getId(), "A-new-long-password-123");
            assertThat(f.encoder.matches("A-new-long-password-123", f.account.getPasswordHash())).isTrue();
            assertThat(f.encoder.matches(temporary, f.account.getPasswordHash())).isFalse();
            assertThat(f.account.mustChangePassword()).isFalse();
            assertThat(f.request.get().getStatus()).isEqualTo(PasswordResetRequestStatus.COMPLETED);
            assertThat(f.request.get().getTemporaryCredentialConsumedAt()).isNotNull();
            assertThat(f.request.get().getCompletedAt()).isNotNull();
            assertThatThrownBy(() -> auth.login(new LoginRequest(f.account.getEmail(), temporary)))
                    .isInstanceOf(com.hiretrack.exception.InvalidCredentialsException.class);
            assertThat(auth.login(new LoginRequest(f.account.getEmail(), "A-new-long-password-123")).mustChangePassword()).isFalse();
        }
    }

    @Test
    void manualPasswordPolicyIsValidatedAndRequestStaysPendingOnInvalidValue() throws Exception {
        Fixture f = new Fixture(user(20, UserRole.STUDENT));
        f.createPendingRequest();
        assertThatThrownBy(() -> f.adminService.sendTemporaryPassword(f.request.get().getId(), f.admin.getId(), "too-short"))
                .isInstanceOf(InvalidOperationException.class).hasMessageContaining("12 to 128");
        assertThat(f.request.get().getStatus()).isEqualTo(PasswordResetRequestStatus.PENDING);
        assertThat(f.mail.get()).isNull();
        String manual = "A-manual-password-123";
        var approved = f.adminService.sendTemporaryPassword(f.request.get().getId(), f.admin.getId(), manual);
        assertThat(approved.status()).isEqualTo(PasswordResetRequestStatus.APPROVED);
        assertThat(f.encoder.matches(manual, f.account.getPasswordHash())).isTrue();
        assertThat(f.mail.get().getTo()).containsExactly(f.account.getEmail());
        assertThat(new AdminTemporaryPasswordRequest("A-manual-password-123").toString()).doesNotContain("A-manual-password-123");
    }

    @Test
    void rejectedRequestNeedsReasonAndCannotLaterReceiveCredential() throws Exception {
        Fixture f = new Fixture(user(30, UserRole.RECRUITER));
        f.createPendingRequest();
        assertThatThrownBy(() -> f.adminService.decide(f.request.get().getId(), f.admin.getId(),
                new AdminPasswordResetDecisionRequest(AdminPasswordResetDecision.REJECT, "  ")))
                .isInstanceOf(InvalidOperationException.class);
        var rejected = f.adminService.decide(f.request.get().getId(), f.admin.getId(),
                new AdminPasswordResetDecisionRequest(AdminPasswordResetDecision.REJECT, "Please contact support."));
        assertThat(rejected.status()).isEqualTo(PasswordResetRequestStatus.REJECTED);
        assertThat(rejected.reviewReason()).isEqualTo("Please contact support.");
        assertThatThrownBy(() -> f.adminService.sendTemporaryPassword(f.request.get().getId(), f.admin.getId(), "A-temporary-password-123"))
                .isInstanceOf(ConflictException.class);
        assertThat(f.mail.get()).isNull();
    }

    @Test
    void smtpFailureLeavesPendingRequestAndAccountCredentialUntouched() throws Exception {
        Fixture f = new Fixture(user(40, UserRole.STUDENT), true);
        f.createPendingRequest();
        String oldHash = f.account.getPasswordHash();
        assertThatThrownBy(() -> f.adminService.sendTemporaryPassword(f.request.get().getId(), f.admin.getId(), "A-manual-password-123"))
                .isInstanceOf(InvalidOperationException.class).hasMessageContaining("delivery");
        assertThat(f.request.get().getStatus()).isEqualTo(PasswordResetRequestStatus.PENDING);
        assertThat(f.account.getPasswordHash()).isEqualTo(oldHash);
        assertThat(f.account.mustChangePassword()).isFalse();
    }

    @Test
    void expiredTemporaryPasswordCannotLoginOrChangePassword() throws Exception {
        Fixture f = new Fixture(user(50, UserRole.ADMIN));
        f.createPendingRequest();
        f.adminService.sendTemporaryPassword(f.request.get().getId(), f.admin.getId(), "A-temporary-password-123");
        setField(f.account, "temporaryPasswordExpiresAt", f.now().minusSeconds(1));
        assertThatThrownBy(() -> f.authentication().login(new LoginRequest(f.account.getEmail(), "A-temporary-password-123")))
                .isInstanceOf(com.hiretrack.exception.InvalidCredentialsException.class);
        assertThatThrownBy(() -> f.service.changeTemporaryPassword(f.account.getId(), "A-new-long-password-123"))
                .isInstanceOf(InvalidOperationException.class).hasMessageContaining("invalid or expired");
        assertThat(f.request.get().getStatus()).isEqualTo(PasswordResetRequestStatus.APPROVED);
    }

    @Test
    void temporaryPasswordCannotBeChosenAgainAsThePermanentPassword() throws Exception {
        Fixture f = new Fixture(user(55, UserRole.STUDENT));
        f.createPendingRequest();
        String temporary = "A-temporary-password-123";
        f.adminService.sendTemporaryPassword(f.request.get().getId(), f.admin.getId(), temporary);
        assertThatThrownBy(() -> f.service.changeTemporaryPassword(f.account.getId(), temporary))
                .isInstanceOf(InvalidOperationException.class).hasMessageContaining("differs");
        assertThat(f.request.get().getStatus()).isEqualTo(PasswordResetRequestStatus.APPROVED);
    }

    @Test
    void issuingAnotherTemporaryPasswordInvalidatesThePreviousCredential() throws Exception {
        Fixture f = new Fixture(user(60, UserRole.STUDENT));
        f.createPendingRequest();
        AdminPasswordResetRequest oldRequest = f.request.get();
        f.adminService.sendTemporaryPassword(oldRequest.getId(), f.admin.getId(), "A-temporary-password-123");
        AdminPasswordResetRequest next = new AdminPasswordResetRequest(f.account);
        setId(next, 901L);
        f.allRequests.add(next);
        f.adminService.sendTemporaryPassword(next.getId(), f.admin.getId(), "Another-temporary-password-123");
        assertThat(oldRequest.getTemporaryCredentialInvalidatedAt()).isNotNull();
        assertThat(f.account.getTemporaryPasswordRequestId()).isEqualTo(next.getId());
        assertThat(f.encoder.matches("Another-temporary-password-123", f.account.getPasswordHash())).isTrue();
    }

    @Test
    void publicRateLimitAndDuplicatePendingRequestAreEnforced() throws Exception {
        Fixture f = new Fixture(user(70, UserRole.STUDENT));
        for (int i = 0; i < PasswordResetService.MAX_EMAIL_REQUESTS_PER_HOUR + 2; i++) {
            assertThat(f.service.requestReset(new PasswordResetRequest(f.account.getEmail()), "10.0.0.1").message())
                    .isEqualTo(PasswordResetService.GENERIC_MESSAGE);
        }
        assertThat(f.requestCreates.get()).isEqualTo(1);
        assertThat(f.mail.get()).isNull();
    }

    @Test
    void normalLoginForAllRolesIsUnchanged() throws Exception {
        Fixture f = new Fixture(user(80, UserRole.STUDENT));
        for (UserRole role : UserRole.values()) {
            User account = user(81 + role.ordinal(), role);
            Fixture roleFixture = new Fixture(account);
            var login = roleFixture.authentication().login(new LoginRequest(account.getEmail(), "old-password-value"));
            assertThat(login.user().role()).isEqualTo(role);
            assertThat(login.mustChangePassword()).isFalse();
        }
        assertThat(f.account.getRole()).isEqualTo(UserRole.STUDENT);
    }

    private static User user(long id, UserRole role) throws Exception {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        User user = new User("Test Account", role.name().toLowerCase() + "@example.test", encoder.encode("old-password-value"), role);
        setId(user, id); return user;
    }
    private static void setId(Object object, long id) throws Exception { setField(object, "id", id); }
    private static void setField(Object object, String name, Object value) throws Exception {
        Field field = object.getClass().getDeclaredField(name); field.setAccessible(true); field.set(object, value);
    }

    private static final class Fixture {
        final AtomicReference<SimpleMailMessage> mail = new AtomicReference<>();
        final AtomicReference<AdminPasswordResetRequest> request = new AtomicReference<>();
        final List<AdminPasswordResetRequest> allRequests = new ArrayList<>();
        final AtomicInteger requestCreates = new AtomicInteger();
        final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        final PasswordResetRateLimiter limiter = new PasswordResetRateLimiter(Clock.fixed(NOW, ZoneOffset.UTC));
        final User account;
        final User admin;
        final AtomicInteger notificationCreates = new AtomicInteger();
        final UserRepository users;
        final PasswordResetRequestRepository requests;
        final PasswordResetService service;
        final AdminPasswordResetService adminService;
        final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        final boolean failMail;

        Fixture(User user) throws Exception { this(user, false); }
        Fixture(User user, boolean failMail) throws Exception {
            account = user; this.failMail = failMail;
            admin = user(UserRole.ADMIN.ordinal() + 100L, UserRole.ADMIN);
            users = proxy(UserRepository.class, Map.of(
                    "findByEmailIgnoreCase", a -> Optional.ofNullable(account).filter(u -> u.getEmail().equalsIgnoreCase((String)a[0])),
                    "lockById", a -> Optional.ofNullable(account.getId().equals(a[0]) ? account : admin.getId().equals(a[0]) ? admin : null),
                    "findById", a -> Optional.ofNullable(account.getId().equals(a[0]) ? account : admin.getId().equals(a[0]) ? admin : null),
                    "findAllByRoleAndAccountStatus", a -> a[0] == UserRole.ADMIN && a[1] == AccountStatus.ACTIVE ? List.of(admin) : List.of(),
                    "save", a -> a[0]));
            NotificationRepository notificationRepository = proxy(NotificationRepository.class,
                    Map.of("save", a -> { notificationCreates.incrementAndGet(); return a[0]; }));
            NotificationService notificationService = new NotificationService(notificationRepository, users);
            requests = proxy(PasswordResetRequestRepository.class, Map.of(
                    "existsByUser_IdAndStatus", a -> allRequests.stream().anyMatch(r -> r.getUser().getId().equals(a[0]) && r.getStatus() == a[1]),
                    "saveAndFlush", a -> { AdminPasswordResetRequest value = (AdminPasswordResetRequest)a[0]; if (value.getId() == null) { setIdQuietly(value, 900 + allRequests.size()); allRequests.add(value); requestCreates.incrementAndGet(); } request.set(value); return value; },
                    "save", a -> { AdminPasswordResetRequest value = (AdminPasswordResetRequest)a[0]; if (!allRequests.contains(value)) allRequests.add(value); request.set(value); return value; },
                    "lockById", a -> allRequests.stream().filter(r -> Long.valueOf(((Number)a[0]).longValue()).equals(r.getId())).findFirst()));
            EmailSender sender = new EmailSender() {
                @Override public boolean isConfigured() { return true; }
                @Override public void send(String to, String subject, String text) {
                    if (Fixture.this.failMail) throw new EmailDeliveryException();
                    SimpleMailMessage sent = new SimpleMailMessage();
                    sent.setTo(to); sent.setSubject(subject); sent.setText(text);
                    mail.set(sent);
                }
            };
            service = new PasswordResetService(users, requests, notificationService, encoder, sender, limiter,
                    HMAC_SECRET, new java.security.SecureRandom(), clock);
            adminService = new AdminPasswordResetService(requests, users, service, clock);
        }
        LocalDateTime now() { return LocalDateTime.ofInstant(NOW, ZoneOffset.UTC); }
        void createPendingRequest() throws Exception {
            service.requestReset(new PasswordResetRequest(account.getEmail()), "127.0.0.1");
        }
        AuthenticationService authentication() throws Exception {
            JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(HMAC_KEY, "HmacSHA256")));
            return new AuthenticationService(users, this.encoder, new JwtTokenService(encoder, 900_000), clock);
        }
    }

    private static void setIdQuietly(Object object, long id) {
        try { setId(object, id); } catch (Exception exception) { throw new IllegalStateException(exception); }
    }
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, Map<String, java.util.function.Function<Object[], Object>> answers) {
        return (T)Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy); case "equals" -> proxy == args[0]; default -> "fake";
            };
            var answer = answers.get(method.getName()); if (answer != null) return answer.apply(args);
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == long.class) return 0L;
            if (method.getReturnType() == int.class) return 0;
            return null;
        });
    }
}
