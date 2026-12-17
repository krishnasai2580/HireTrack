package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.service.DevelopmentStudentPasswordResetService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class DevelopmentStudentPasswordResetServiceTests {

    private static final String TARGET_EMAIL = "hiretrack.test.20261215165139@example.com";
    private static final String NEW_PASSWORD = "new-development-password-2026";

    @Test
    void resetsOnlyTargetStudentsPasswordUsingBcryptAndPreservesOtherAccountFields() throws Exception {
        User student = new User("HireTrack Test Student", TARGET_EMAIL, "old-password-hash", UserRole.STUDENT);
        student.updateContact("HireTrack Test Student", "555-0101");
        setId(student, 44L);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        AtomicReference<User> saved = new AtomicReference<>();
        AtomicReference<String> lookedUpEmail = new AtomicReference<>();
        var service = new DevelopmentStudentPasswordResetService(repository(student, saved, lookedUpEmail,
                new AtomicInteger()), encoder);

        service.resetPassword(NEW_PASSWORD);

        assertThat(lookedUpEmail.get()).isEqualTo(TARGET_EMAIL);
        assertThat(saved.get()).isSameAs(student);
        assertThat(student.getPasswordHash()).startsWith("$2").isNotEqualTo(NEW_PASSWORD);
        assertThat(encoder.matches(NEW_PASSWORD, student.getPasswordHash())).isTrue();
        assertThat(student.getId()).isEqualTo(44L);
        assertThat(student.getFullName()).isEqualTo("HireTrack Test Student");
        assertThat(student.getEmail()).isEqualTo(TARGET_EMAIL);
        assertThat(student.getPhone()).isEqualTo("555-0101");
        assertThat(student.getRole()).isEqualTo(UserRole.STUDENT);
        assertThat(student.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void missingPasswordFailsBeforeLookingUpOrSavingAnAccount() {
        AtomicInteger calls = new AtomicInteger();
        var service = new DevelopmentStudentPasswordResetService(repository(null, new AtomicReference<>(),
                new AtomicReference<>(), calls), new BCryptPasswordEncoder(4));

        assertThatThrownBy(() -> service.resetPassword("  "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("HIRETRACK_DEV_STUDENT_RESET_PASSWORD");
        assertThat(calls).hasValue(0);
    }

    @Test
    void rejectsPasswordsOutsideRegistrationLengthRules() {
        AtomicInteger calls = new AtomicInteger();
        var service = new DevelopmentStudentPasswordResetService(repository(null, new AtomicReference<>(),
                new AtomicReference<>(), calls), new BCryptPasswordEncoder(4));

        assertThatThrownBy(() -> service.resetPassword("short"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("12 and 128");
        assertThatThrownBy(() -> service.resetPassword("x".repeat(129)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("12 and 128");
        assertThat(calls).hasValue(0);
    }

    @Test
    void missingTargetAccountFailsWithoutSaving() {
        AtomicReference<User> saved = new AtomicReference<>();
        var service = new DevelopmentStudentPasswordResetService(repository(null, saved,
                new AtomicReference<>(), new AtomicInteger()), new BCryptPasswordEncoder(4));

        assertThatThrownBy(() -> service.resetPassword(NEW_PASSWORD))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("account was not found");
        assertThat(saved).hasValue(null);
    }

    @Test
    void nonStudentAtTargetEmailIsNotChangedOrSaved() {
        User admin = new User("Existing Admin", TARGET_EMAIL, "unchanged-hash", UserRole.ADMIN);
        AtomicReference<User> saved = new AtomicReference<>();
        var service = new DevelopmentStudentPasswordResetService(repository(admin, saved,
                new AtomicReference<>(), new AtomicInteger()), new BCryptPasswordEncoder(4));

        assertThatThrownBy(() -> service.resetPassword(NEW_PASSWORD))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not a STUDENT");
        assertThat(saved).hasValue(null);
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(admin.getPasswordHash()).isEqualTo("unchanged-hash");
    }

    private static void setId(User user, Long id) throws Exception {
        Field field = User.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(user, id);
    }

    private static UserRepository repository(User account, AtomicReference<User> saved,
            AtomicReference<String> lookedUpEmail, AtomicInteger calls) {
        return (UserRepository) Proxy.newProxyInstance(UserRepository.class.getClassLoader(),
                new Class<?>[] { UserRepository.class }, (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "DevelopmentResetTestRepository";
                            default -> null;
                        };
                    }
                    return switch (method.getName()) {
                        case "findByEmailIgnoreCase" -> {
                            calls.incrementAndGet();
                            lookedUpEmail.set((String) args[0]);
                            yield account == null ? Optional.empty() : Optional.of(account);
                        }
                        case "save" -> {
                            saved.set((User) args[0]);
                            yield args[0];
                        }
                        default -> throw new UnsupportedOperationException("Unexpected repository call: " + method.getName());
                    };
                });
    }
}
