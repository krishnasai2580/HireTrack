package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.service.AdminBootstrapService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class AdminBootstrapServiceTests {
    private static final String PASSWORD = "a-strong-bootstrap-password";

    @Test
    void createsAdminWithBcryptHash() {
        AtomicReference<User> saved = new AtomicReference<>();
        UserRepository users = repository(Optional.empty(), saved);
        var encoder = new BCryptPasswordEncoder(4);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var service = new AdminBootstrapService(users, encoder, factory.getValidator());

            var result = service.bootstrap("admin@example.com", "HireTrack Admin", PASSWORD);

            assertThat(result).isEqualTo(AdminBootstrapService.BootstrapResult.CREATED);
            assertThat(saved.get().getRole()).isEqualTo(UserRole.ADMIN);
            assertThat(saved.get().getPasswordHash()).startsWith("$2").isNotEqualTo(PASSWORD);
            assertThat(encoder.matches(PASSWORD, saved.get().getPasswordHash())).isTrue();
        }
    }

    @Test
    void existingAdminIsNotDuplicatedOrChanged() {
        User original = new User("Existing Admin", "admin@example.com", "existing-hash", UserRole.ADMIN);
        AtomicReference<User> saved = new AtomicReference<>();
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var service = new AdminBootstrapService(repository(Optional.of(original), saved),
                    new BCryptPasswordEncoder(4), factory.getValidator());

            assertThat(service.bootstrap("admin@example.com", "Replacement", PASSWORD))
                    .isEqualTo(AdminBootstrapService.BootstrapResult.ALREADY_ADMIN);
            assertThat(saved.get()).isNull();
            assertThat(original.getFullName()).isEqualTo("Existing Admin");
            assertThat(original.getPasswordHash()).isEqualTo("existing-hash");
        }
    }

    @Test
    void existingNonAdminEmailFailsWithoutChangingAccount() {
        User student = new User("Existing Student", "student@example.com", "existing-hash", UserRole.STUDENT);
        AtomicReference<User> saved = new AtomicReference<>();
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var service = new AdminBootstrapService(repository(Optional.of(student), saved),
                    new BCryptPasswordEncoder(4), factory.getValidator());

            assertThatThrownBy(() -> service.bootstrap("student@example.com", "Admin", PASSWORD))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("non-admin");
            assertThat(saved.get()).isNull();
            assertThat(student.getRole()).isEqualTo(UserRole.STUDENT);
            assertThat(student.getPasswordHash()).isEqualTo("existing-hash");
        }
    }

    @Test
    void missingConfigurationSkipsButPartialConfigurationFails() {
        AtomicReference<User> saved = new AtomicReference<>();
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var service = new AdminBootstrapService(repository(Optional.empty(), saved),
                    new BCryptPasswordEncoder(4), factory.getValidator());

            assertThat(service.bootstrap(null, null, null))
                    .isEqualTo(AdminBootstrapService.BootstrapResult.NOT_CONFIGURED);
            assertThatThrownBy(() -> service.bootstrap("admin@example.com", null, PASSWORD))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("BOOTSTRAP_ADMIN_FULL_NAME");
            assertThat(saved.get()).isNull();
        }
    }

    private static UserRepository repository(Optional<User> existing, AtomicReference<User> saved) {
        return (UserRepository) Proxy.newProxyInstance(UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "findByEmailIgnoreCase" -> existing;
                    case "save" -> {
                        User user = (User) args[0];
                        saved.set(user);
                        yield user;
                    }
                    case "toString" -> "InMemoryUserRepository";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException("Unexpected repository call: " + method.getName());
                });
    }
}
