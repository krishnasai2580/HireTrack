package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Optional;
import javax.crypto.spec.SecretKeySpec;
import com.hiretrack.dto.request.LoginRequest;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.InvalidCredentialsException;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.security.JwtTokenService;
import com.hiretrack.service.AuthenticationService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;

class AuthenticationServiceTests {

    private static final byte[] KEY = new byte[32];

    @Test
    void bcryptHashIsOneWayAndOnlyCorrectPasswordMatches() {
        BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(4);
        String hash = bcrypt.encode("a-strong-password");

        assertThat(hash).startsWith("$2a$").isNotEqualTo("a-strong-password");
        assertThat(bcrypt.matches("a-strong-password", hash)).isTrue();
        assertThat(bcrypt.matches("wrong-password", hash)).isFalse();
    }

    @Test
    void loginReturnsSignedTokenAndSafeUserOnly() throws Exception {
        BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(4);
        String hash = bcrypt.encode("a-strong-password");
        User user = new User("Example Student", "student@example.com", hash, UserRole.STUDENT);
        setId(user, 71L);

        UserRepository users = fakeUsers(Map.of("student@example.com", user));
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(KEY, "HmacSHA256")));
        AuthenticationService service = new AuthenticationService(users, bcrypt, new JwtTokenService(encoder, 900_000));

        var response = service.login(new LoginRequest("student@example.com", "a-strong-password"));
        JwtDecoder decoder = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(KEY, "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256).build();

        assertThat(((Number) decoder.decode(response.accessToken()).getClaim("uid")).longValue()).isEqualTo(71L);
        assertThat(response.user().role()).isEqualTo(UserRole.STUDENT);
        assertThat(response.user().getClass().getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .doesNotContain("password", "passwordHash");
        assertThat(new LoginRequest("student@example.com", "a-strong-password").toString())
                .doesNotContain("a-strong-password");
    }

    @Test
    void loginUsesSameGenericFailureForUnknownWrongPasswordAndInactiveAccount() {
        BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(4);
        User active = new User("Example Student", "student@example.com", bcrypt.encode("correct-password"), UserRole.STUDENT);
        User inactive = new User("Inactive Student", "inactive@example.com", bcrypt.encode("correct-password"), UserRole.STUDENT);
        inactive.changeAccountStatus(AccountStatus.SUSPENDED);
        UserRepository users = fakeUsers(Map.of("student@example.com", active, "inactive@example.com", inactive));
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(KEY, "HmacSHA256")));
        AuthenticationService service = new AuthenticationService(users, bcrypt, new JwtTokenService(encoder, 900_000));

        assertThatThrownBy(() -> service.login(new LoginRequest("unknown@example.com", "any-password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password.");
        assertThatThrownBy(() -> service.login(new LoginRequest("student@example.com", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password.");
        assertThatThrownBy(() -> service.login(new LoginRequest("inactive@example.com", "correct-password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password.");
    }

    private static void setId(User user, Long id) throws Exception {
        Field field = User.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(user, id);
    }

    private static UserRepository fakeUsers(Map<String, User> accounts) {
        return (UserRepository) Proxy.newProxyInstance(UserRepository.class.getClassLoader(),
                new Class<?>[] { UserRepository.class }, (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "TestUserRepository";
                            default -> null;
                        };
                    }
                    if (method.getName().equals("findByEmailIgnoreCase")) {
                        return Optional.ofNullable(accounts.get((String) args[0]));
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }
}
