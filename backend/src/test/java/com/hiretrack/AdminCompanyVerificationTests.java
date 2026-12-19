package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.hiretrack.dto.request.CompanyVerificationRequest;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.CompanyLegalForm;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.CompanyRepository;
import com.hiretrack.repository.CompanyVerificationDocumentRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.service.CompanyVerificationService;
import com.hiretrack.service.PrivateCompanyDocumentStorage;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class AdminCompanyVerificationTests {
    @Test
    void adminCanVerifyAndRejectAndDecisionAuditIsRecorded() throws Exception {
        Company verify = company(1L);
        Company reject = company(2L);
        var fixture = new Fixture(verify, reject);

        var verified = fixture.service.review(1L, 9L, new CompanyVerificationRequest(VerificationStatus.VERIFIED, null));
        var rejected = fixture.service.review(2L, 9L, new CompanyVerificationRequest(VerificationStatus.REJECTED, "Registration details could not be validated."));

        assertThat(verified.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(verify.getReviewer().getId()).isEqualTo(9L);
        assertThat(verify.getReviewedAt()).isNotNull();
        assertThat(rejected.verificationStatus()).isEqualTo(VerificationStatus.REJECTED);
        assertThat(reject.getReviewReason()).isEqualTo("Registration details could not be validated.");
    }

    @Test
    void rejectionRequiresReasonAndApprovalRequiresDetailsAndEvidence() throws Exception {
        var fixture = new Fixture(company(1L));
        assertThatThrownBy(() -> fixture.service.review(1L, 9L,
                new CompanyVerificationRequest(VerificationStatus.REJECTED, "  ")))
                .isInstanceOf(InvalidOperationException.class);
        fixture.withoutDocuments = true;
        assertThatThrownBy(() -> fixture.service.review(1L, 9L,
                new CompanyVerificationRequest(VerificationStatus.VERIFIED, null)))
                .isInstanceOf(InvalidOperationException.class);
    }

    @Test
    void nonPendingCompanyAndInvalidStatusAreRejected() throws Exception {
        Company company = company(1L);
        var fixture = new Fixture(company);
        company.changeVerificationStatus(VerificationStatus.REJECTED);
        assertThatThrownBy(() -> fixture.service.review(1L, 9L,
                new CompanyVerificationRequest(VerificationStatus.VERIFIED, null)))
                .isInstanceOf(ConflictException.class);
        company.changeVerificationStatus(VerificationStatus.PENDING);
        assertThatThrownBy(() -> fixture.service.review(1L, 9L,
                new CompanyVerificationRequest(VerificationStatus.PENDING, null)))
                .isInstanceOf(InvalidOperationException.class);
    }

    @Test
    void reviewRequiresAnAdminActorAndMissingCompanyIsNotFound() throws Exception {
        var fixture = new Fixture(company(1L));
        assertThatThrownBy(() -> fixture.service.review(1L, 8L,
                new CompanyVerificationRequest(VerificationStatus.VERIFIED, null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> fixture.service.review(99L, 9L,
                new CompanyVerificationRequest(VerificationStatus.VERIFIED, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void companyDetailsRemainUnchangedAfterReview() throws Exception {
        Company company = company(1L);
        var fixture = new Fixture(company);
        fixture.service.review(1L, 9L, new CompanyVerificationRequest(VerificationStatus.VERIFIED, null));
        assertThat(company.getCompanyName()).isEqualTo("Example Company");
        assertThat(company.getLegalName()).isEqualTo("Example Company Limited");
        assertThat(company.getCinLlpin()).isEqualTo("A".repeat(21));
        assertThat(company.getRegisteredAddress()).isEqualTo("Registered office address");
    }

    private static Company company(long id) throws Exception {
        Company company = new Company("Example Company");
        company.updateDetails("Company details stay intact.", "https://example.com", "Software", "Remote");
        company.updateLegalDetails("Example Company Limited", CompanyLegalForm.PRIVATE_LIMITED,
                "A".repeat(21), null, "legal@example.com", "Registered office address", null);
        Field idField = Company.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(company, id);
        return company;
    }

    private static final class Fixture {
        private final Map<Long, Company> records = new HashMap<>();
        private boolean withoutDocuments;
        private final User admin = user(9L, UserRole.ADMIN);
        private final User student = user(8L, UserRole.STUDENT);
        private final CompanyRepository companies = (CompanyRepository) Proxy.newProxyInstance(
                CompanyRepository.class.getClassLoader(), new Class<?>[]{CompanyRepository.class}, (proxy, method, args) -> {
                    if (method.getName().equals("findById") || method.getName().equals("lockById"))
                        return Optional.ofNullable(records.get(args[0]));
                    if (method.getName().equals("save")) return args[0];
                    if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
                    return null;
                });
        private final UserRepository users = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(), new Class<?>[]{UserRepository.class}, (proxy, method, args) -> {
                    if (method.getName().equals("findById")) {
                        return Long.valueOf(9L).equals(args[0]) ? Optional.of(admin)
                                : Long.valueOf(8L).equals(args[0]) ? Optional.of(student) : Optional.empty();
                    }
                    if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
                    return null;
                });
        private final CompanyVerificationDocumentRepository docs = (CompanyVerificationDocumentRepository) Proxy.newProxyInstance(
                CompanyVerificationDocumentRepository.class.getClassLoader(),
                new Class<?>[]{CompanyVerificationDocumentRepository.class}, (proxy, method, args) -> {
                    if (method.getName().equals("existsByCompany_Id")) return !withoutDocuments;
                    if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
                    return null;
                });
        private final RecruiterProfileRepository recruiters = (RecruiterProfileRepository) Proxy.newProxyInstance(
                RecruiterProfileRepository.class.getClassLoader(), new Class<?>[]{RecruiterProfileRepository.class},
                (proxy, method, args) -> method.getName().equals("findByUser_Id") ? Optional.empty()
                        : method.getDeclaringClass() == Object.class ? objectMethod(proxy, method.getName(), args) : null);
        private final CompanyVerificationService service = new CompanyVerificationService(companies, docs, users,
                recruiters, new PrivateCompanyDocumentStorage(Path.of("target", "test-company-documents").toString()));

        Fixture(Company... companiesToAdd) {
            for (Company company : companiesToAdd) records.put(company.getId(), company);
        }
    }

    private static User user(Long id, UserRole role) {
        User user = new User("Test " + role, role.name().toLowerCase() + "@example.com", "encoded", role);
        try {
            Field field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
        return user;
    }

    private static Object objectMethod(Object proxy, String name, Object[] args) {
        return switch (name) {
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "test-proxy";
            default -> null;
        };
    }
}
