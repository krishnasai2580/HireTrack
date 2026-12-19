package com.hiretrack;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.hiretrack.repository.PasswordResetRequestRepository;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.security.JwtTokenService;
import com.hiretrack.service.AuthenticationService;
import com.hiretrack.service.AdminPasswordResetService;
import com.hiretrack.service.NotificationService;
import com.hiretrack.service.PasswordResetService;
import com.hiretrack.service.PasswordResetRateLimiter;
import java.lang.reflect.Proxy;
import java.security.SecureRandom;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminPasswordResetServiceBeanTests {

    @Test
    void springUsesAutowiredProductionConstructorWhenClockTestConstructorAlsoExists() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getBeanFactory().registerSingleton("passwordResetRequests",
                    noOpProxy(PasswordResetRequestRepository.class));
            context.getBeanFactory().registerSingleton("users", noOpProxy(UserRepository.class));
            context.getBeanFactory().registerSingleton("passwordResets", passwordResetService());
            context.registerBean(AdminPasswordResetService.class);

            context.refresh();

            assertNotNull(context.getBean(AdminPasswordResetService.class));
        }
    }

    @Test
    void springUsesAuthenticationProductionConstructorWhenClockTestConstructorAlsoExists() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getBeanFactory().registerSingleton("users", noOpProxy(UserRepository.class));
            PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
            context.getBeanFactory().registerSingleton("passwordEncoder", passwordEncoder);
            context.getBeanFactory().registerSingleton("tokens", new JwtTokenService(null, 900_000));
            context.registerBean(AuthenticationService.class);

            context.refresh();

            assertNotNull(context.getBean(AuthenticationService.class));
        }
    }

    private static PasswordResetService passwordResetService() {
        return new PasswordResetService(null, null, (NotificationService) null, null,
                (JavaMailSender) null, new PasswordResetRateLimiter(), "", "", "",
                new SecureRandom(), Clock.systemUTC());
    }

    @SuppressWarnings("unchecked")
    private static <T> T noOpProxy(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, args) -> null);
    }
}
