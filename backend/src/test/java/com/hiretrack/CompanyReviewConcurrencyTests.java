package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;

import com.hiretrack.dto.request.CompanyVerificationRequest;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.CompanyLegalForm;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.repository.CompanyRepository;
import com.hiretrack.repository.CompanyVerificationDocumentRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.service.CompanyVerificationService;
import com.hiretrack.service.PrivateCompanyDocumentStorage;
import jakarta.persistence.LockModeType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.Lock;

class CompanyReviewConcurrencyTests {
    @TempDir Path temp;

    @Test
    void companyReviewRepositoryUsesPessimisticWriteLock() throws Exception {
        Method lockMethod = CompanyRepository.class.getMethod("lockById", Long.class);
        assertThat(lockMethod.getAnnotation(Lock.class).value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }

    @Test
    void simultaneousApproveAndRejectAllowOnlyOneDecisionToCommit() throws Exception {
        Company company = new Company("Concurrent Co");
        company.updateLegalDetails("Concurrent Co Ltd", CompanyLegalForm.OTHER, null, null,
                "legal@example.test", "Registered address", LocalDate.of(2020, 1, 1));
        setId(company, 44L);
        User admin = new User("Admin", "admin@example.test", "encoded", UserRole.ADMIN);
        setId(admin, 9L);

        CountDownLatch firstInsideReview = new CountDownLatch(1);
        CountDownLatch secondRequestedLock = new CountDownLatch(1);
        CountDownLatch firstSaved = new CountDownLatch(1);
        AtomicInteger lockCalls = new AtomicInteger();
        AtomicInteger saveCalls = new AtomicInteger();

        CompanyRepository companies = proxy(CompanyRepository.class, (method, args) -> {
            if (method.equals("lockById")) {
                if (lockCalls.incrementAndGet() == 1) {
                    firstInsideReview.countDown();
                    return Optional.of(company);
                }
                secondRequestedLock.countDown();
                await(firstSaved);
                return Optional.of(company);
            }
            if (method.equals("save")) {
                if (saveCalls.incrementAndGet() == 1) firstSaved.countDown();
                return args[0];
            }
            return null;
        });
        UserRepository users = proxy(UserRepository.class, (method, args) ->
                method.equals("findById") && Long.valueOf(9).equals(args[0]) ? Optional.of(admin) : Optional.empty());
        CompanyVerificationDocumentRepository documents = proxy(CompanyVerificationDocumentRepository.class,
                (method, args) -> method.equals("existsByCompany_Id") ? true : null);
        RecruiterProfileRepository recruiters = proxy(RecruiterProfileRepository.class, (method, args) -> null);
        CompanyVerificationService service = new CompanyVerificationService(companies, documents, users, recruiters,
                new PrivateCompanyDocumentStorage(temp.toString()));

        try (var pool = Executors.newFixedThreadPool(2)) {
            var approve = pool.submit(() -> service.review(44L, 9L,
                    new CompanyVerificationRequest(VerificationStatus.VERIFIED, null)));
            assertThat(firstInsideReview.await(2, TimeUnit.SECONDS)).isTrue();
            var reject = pool.submit(() -> {
                try {
                    service.review(44L, 9L,
                            new CompanyVerificationRequest(VerificationStatus.REJECTED, "Decision race test."));
                    return null;
                } catch (RuntimeException exception) {
                    return exception;
                }
            });
            assertThat(secondRequestedLock.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(approve.get(2, TimeUnit.SECONDS).verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
            assertThat(reject.get(2, TimeUnit.SECONDS)).isInstanceOf(ConflictException.class);
        }
        assertThat(company.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(saveCalls.get()).isEqualTo(1);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(2, TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for the serialized review.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Review test interrupted.", exception);
        }
    }

    private static void setId(Object target, Long id) throws Exception {
        setField(target, "id", id);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Answers answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "company-review-lock-test-proxy";
                default -> null;
            };
            return answers.answer(method.getName(), args == null ? new Object[0] : args);
        });
    }

    @FunctionalInterface
    private interface Answers { Object answer(String method, Object[] args) throws Exception; }
}
