package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;

import com.hiretrack.controller.AdminPasswordResetController;
import com.hiretrack.dto.request.AdminPasswordResetDecisionRequest;
import com.hiretrack.dto.request.AdminPasswordResetDecision;
import com.hiretrack.entity.AdminPasswordResetRequest;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.dto.response.AdminPasswordResetRequestResponse;
import com.hiretrack.entity.PasswordResetRequestStatus;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.repository.PasswordResetRequestRepository;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.service.AdminPasswordResetService;
import com.hiretrack.service.PasswordResetService;
import com.hiretrack.service.EmailSender;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.atomic.AtomicInteger;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

class AdminPasswordResetWorkflowTests {
    @Test
    void adminRequestControllerIsRestrictedToAdminRole() {
        assertThat(AdminPasswordResetController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void concurrentDecisionsAllowOnlyOneTransitionFromPending() throws Exception {
        User admin = new User("Admin", "admin@example.test", "encoded", UserRole.ADMIN);
        setId(admin, 10L);
        User student = new User("Student", "student@example.test", "encoded", UserRole.STUDENT);
        setId(student, 11L);
        AdminPasswordResetRequest request = new AdminPasswordResetRequest(student);
        setId(request, 90L);
        AtomicReference<AdminPasswordResetRequest> stored = new AtomicReference<>(request);
        ReentrantLock rowLock = new ReentrantLock();
        PasswordResetRequestRepository requests = proxy(PasswordResetRequestRepository.class, Map.of(
                "lockById", args -> {
                    rowLock.lock();
                    if (stored.get().getStatus() != com.hiretrack.entity.PasswordResetRequestStatus.PENDING) rowLock.unlock();
                    return Optional.of(stored.get());
                },
                "save", args -> {
                    stored.set((AdminPasswordResetRequest)args[0]);
                    rowLock.unlock();
                    return args[0];
                }));
        UserRepository users = proxy(UserRepository.class, Map.of("findById", args -> Optional.of(admin)));
        AdminPasswordResetService service = new AdminPasswordResetService(requests, users, (PasswordResetService)null);
        Callable<Object> decision = () -> {
            try {
                return service.decide(90L, 10L,
                        new AdminPasswordResetDecisionRequest(AdminPasswordResetDecision.REJECT, "Reviewed by Admin."));
            } catch (ConflictException conflict) {
                return conflict;
            }
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(decision);
            var second = executor.submit(decision);
            Object firstResult = first.get();
            Object secondResult = second.get();
            assertThat(java.util.List.of(firstResult, secondResult).stream()
                    .filter(AdminPasswordResetRequestResponse.class::isInstance)).hasSize(1);
            assertThat(java.util.List.of(firstResult, secondResult).stream()
                    .filter(ConflictException.class::isInstance)).hasSize(1);
            assertThat(stored.get().getStatus()).isEqualTo(com.hiretrack.entity.PasswordResetRequestStatus.REJECTED);
        }
    }

    @Test
    void concurrentTemporaryPasswordApprovalsIssueOnlyOneCredential() throws Exception {
        User admin = new User("Admin", "admin@example.test", "encoded", UserRole.ADMIN);
        setId(admin, 20L);
        User student = new User("Student", "student@example.test", "encoded", UserRole.STUDENT);
        setId(student, 21L);
        AdminPasswordResetRequest request = new AdminPasswordResetRequest(student);
        setId(request, 91L);
        AtomicReference<AdminPasswordResetRequest> stored = new AtomicReference<>(request);
        AtomicInteger issues = new AtomicInteger();
        ReentrantLock rowLock = new ReentrantLock();
        PasswordResetRequestRepository requests = proxy(PasswordResetRequestRepository.class, Map.of(
                "lockById", args -> {
                    rowLock.lock();
                    if (stored.get().getStatus() != PasswordResetRequestStatus.PENDING) {
                        rowLock.unlock();
                    }
                    return Optional.of(stored.get());
                },
                "save", args -> {
                    stored.set((AdminPasswordResetRequest)args[0]);
                    if (rowLock.isHeldByCurrentThread()) rowLock.unlock();
                    return args[0];
                }));
        UserRepository users = proxy(UserRepository.class, Map.of("findById", args -> Optional.of(admin)));
        PasswordResetService issuer = new PasswordResetService(null, null, null, null, (EmailSender) null, null,
                "", new java.security.SecureRandom(), Clock.systemUTC()) {
            @Override public void issueTemporaryPassword(AdminPasswordResetRequest target, User reviewer, String password) {
                issues.incrementAndGet();
                target.approveWithTemporaryCredential(reviewer, java.time.LocalDateTime.now().plusMinutes(15),
                        java.time.LocalDateTime.now());
            }
        };
        AdminPasswordResetService service = new AdminPasswordResetService(requests, users, issuer);
        Callable<Object> action = () -> {
            try { return service.sendTemporaryPassword(91L, 20L, "A-temporary-password-123"); }
            catch (ConflictException conflict) { return conflict; }
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstFuture = executor.submit(action);
            var secondFuture = executor.submit(action);
            Object first = firstFuture.get();
            Object second = secondFuture.get();
            assertThat(java.util.List.of(first, second).stream()
                    .filter(AdminPasswordResetRequestResponse.class::isInstance)).hasSize(1);
            assertThat(java.util.List.of(first, second).stream().filter(ConflictException.class::isInstance)).hasSize(1);
        }
        assertThat(issues).hasValue(1);
        assertThat(stored.get().getStatus()).isEqualTo(PasswordResetRequestStatus.APPROVED);
    }

    private static void setId(Object target, long id) throws Exception {
        Field idField = target.getClass().getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(target, id);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Map<String, java.util.function.Function<Object[], Object>> answers) {
        return (T)Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> "fake";
            };
            var answer = answers.get(method.getName());
            if (answer != null) return answer.apply(args);
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == long.class) return 0L;
            return null;
        });
    }
}
