package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Optional;

import com.hiretrack.dto.request.RecruiterProfileRequest;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.CompanyRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.service.RecruiterProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

class AdminRecruiterOnboardingTests {
    @Test
    void onboardPromotesActiveStudentAndCreatesCompanyLinkedProfile() throws Exception {
        User user = user(3L, UserRole.STUDENT, AccountStatus.ACTIVE);
        Company company = company(1L, VerificationStatus.VERIFIED);
        Fixture fixture = new Fixture(user, company);

        var response = fixture.service().onboardByAdmin(new RecruiterProfileRequest(3L, 1L, "HR Manager"));

        assertThat(user.getRole()).isEqualTo(UserRole.RECRUITER);
        assertThat(response.userId()).isEqualTo(3L);
        assertThat(response.companyId()).isEqualTo(1L);
        assertThat(response.designation()).isEqualTo("HR Manager");
        assertThat(fixture.savedProfile).isNotNull();
        assertThat(fixture.savedProfile.getUser()).isSameAs(user);
        assertThat(fixture.savedProfile.getCompany()).isSameAs(company);
    }

    @Test
    void missingUserAndCompanyReturnNotFoundWithoutChangingRole() throws Exception {
        User user = user(3L, UserRole.STUDENT, AccountStatus.ACTIVE);
        Company company = company(1L, VerificationStatus.VERIFIED);
        Fixture missingUser = new Fixture(user, company).withoutUser();
        Fixture missingCompany = new Fixture(user, company).withoutCompany();

        assertThatThrownBy(() -> missingUser.service()
                .onboardByAdmin(new RecruiterProfileRequest(3L, 1L, null)))
                .isInstanceOf(ResourceNotFoundException.class).hasMessageContaining("User not found");
        assertThatThrownBy(() -> missingCompany.service()
                .onboardByAdmin(new RecruiterProfileRequest(3L, 1L, null)))
                .isInstanceOf(ResourceNotFoundException.class).hasMessageContaining("Company not found");
        assertThat(user.getRole()).isEqualTo(UserRole.STUDENT);
    }

    @Test
    void pendingCompanyCanReceiveRecruiterForSubmissionButRejectedCompanyCannot() throws Exception {
        User pendingUser = user(3L, UserRole.STUDENT, AccountStatus.ACTIVE);
        Company pending = company(1L, VerificationStatus.PENDING);
        Fixture pendingFixture = new Fixture(pendingUser, pending);
        var created = pendingFixture.service().onboardByAdmin(new RecruiterProfileRequest(3L, 1L, "HR Manager"));
        assertThat(created.companyId()).isEqualTo(1L);
        assertThat(pendingUser.getRole()).isEqualTo(UserRole.RECRUITER);
        assertThat(pending.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);

        User rejectedUser = user(4L, UserRole.STUDENT, AccountStatus.ACTIVE);
        Fixture rejectedFixture = new Fixture(rejectedUser, company(2L, VerificationStatus.REJECTED));
        assertThatThrownBy(() -> rejectedFixture.service()
                .onboardByAdmin(new RecruiterProfileRequest(4L, 2L, "HR Manager")))
                .isInstanceOf(InvalidOperationException.class);
        assertThat(rejectedUser.getRole()).isEqualTo(UserRole.STUDENT);
        assertThat(rejectedFixture.savedProfile).isNull();
    }

    @Test
    void duplicateProfileAndAdminRoleAreNeverChanged() throws Exception {
        User student = user(3L, UserRole.STUDENT, AccountStatus.ACTIVE);
        Company verified = company(1L, VerificationStatus.VERIFIED);
        Fixture duplicate = new Fixture(student, verified);
        duplicate.existingProfile = new RecruiterProfile(student, verified, "Existing");
        assertThatThrownBy(() -> duplicate.service().onboardByAdmin(new RecruiterProfileRequest(3L, 1L, null)))
                .isInstanceOf(ConflictException.class);
        assertThat(student.getRole()).isEqualTo(UserRole.STUDENT);
        assertThat(duplicate.savedProfile).isNull();

        User admin = user(2L, UserRole.ADMIN, AccountStatus.ACTIVE);
        Fixture adminFixture = new Fixture(admin, verified);
        assertThatThrownBy(() -> adminFixture.service()
                .onboardByAdmin(new RecruiterProfileRequest(2L, 1L, "HR Manager")))
                .isInstanceOf(ConflictException.class).hasMessageContaining("ADMIN");
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(adminFixture.savedProfile).isNull();
    }

    @Test
    void onlyActiveStudentsAreEligible() throws Exception {
        for (User candidate : new User[]{
                user(4L, UserRole.RECRUITER, AccountStatus.ACTIVE),
                user(5L, UserRole.STUDENT, AccountStatus.SUSPENDED)}) {
            Fixture fixture = new Fixture(candidate, company(1L, VerificationStatus.VERIFIED));
            assertThatThrownBy(() -> fixture.service()
                    .onboardByAdmin(new RecruiterProfileRequest(candidate.getId(), 1L, null)))
                    .isInstanceOf(InvalidOperationException.class);
            assertThat(fixture.savedProfile).isNull();
        }
    }

    @Test
    void failedProfileSaveRollsBackRoleChangeWithinTransaction() throws Exception {
        User user = user(3L, UserRole.STUDENT, AccountStatus.ACTIVE);
        Fixture fixture = new Fixture(user, company(1L, VerificationStatus.VERIFIED));
        fixture.failProfileSave = true;
        var service = fixture.service();
        assertThat(RecruiterProfileService.class.getMethod("onboardByAdmin", RecruiterProfileRequest.class)
                .isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class)).isTrue();
        PlatformTransactionManager rollbackManager = new RoleRollbackTransactionManager(user);
        TransactionTemplate transaction = new TransactionTemplate(rollbackManager);

        assertThatThrownBy(() -> transaction.execute(status -> service
                .onboardByAdmin(new RecruiterProfileRequest(3L, 1L, "HR Manager"))))
                .isInstanceOf(IllegalStateException.class).hasMessage("Simulated profile persistence failure");

        assertThat(user.getRole()).isEqualTo(UserRole.STUDENT);
        assertThat(fixture.savedProfile).isNull();
    }

    private static User user(long id, UserRole role, AccountStatus status) throws Exception {
        User user = new User("HireTrack User", "user" + id + "@example.com", "encoded-password", role);
        user.changeAccountStatus(status);
        setId(user, id);
        return user;
    }

    private static Company company(long id, VerificationStatus status) throws Exception {
        Company company = new Company("Verified Company");
        company.changeVerificationStatus(status);
        setId(company, id);
        return company;
    }

    private static void setId(Object entity, long id) throws Exception {
        Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }

    private static final class Fixture {
        private final User user;
        private final Company company;
        private RecruiterProfile existingProfile;
        private RecruiterProfile savedProfile;
        private boolean hideUser;
        private boolean hideCompany;
        private boolean failProfileSave;

        private Fixture(User user, Company company) {
            this.user = user;
            this.company = company;
        }

        private Fixture withoutUser() { hideUser = true; return this; }
        private Fixture withoutCompany() { hideCompany = true; return this; }

        private RecruiterProfileService service() {
            UserRepository users = (UserRepository) Proxy.newProxyInstance(UserRepository.class.getClassLoader(),
                    new Class<?>[]{UserRepository.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "findById" -> !hideUser && user.getId().equals(args[0]) ? Optional.of(user) : Optional.empty();
                        case "save" -> args[0];
                        case "toString" -> "InMemoryUserRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            CompanyRepository companies = (CompanyRepository) Proxy.newProxyInstance(CompanyRepository.class.getClassLoader(),
                    new Class<?>[]{CompanyRepository.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "findById" -> !hideCompany && company.getId().equals(args[0]) ? Optional.of(company) : Optional.empty();
                        case "toString" -> "InMemoryCompanyRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            RecruiterProfileRepository profiles = (RecruiterProfileRepository) Proxy.newProxyInstance(
                    RecruiterProfileRepository.class.getClassLoader(), new Class<?>[]{RecruiterProfileRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "findByUser_Id" -> existingProfile != null
                                ? Optional.of(existingProfile) : Optional.empty();
                        case "save" -> {
                            if (failProfileSave) throw new IllegalStateException("Simulated profile persistence failure");
                            savedProfile = (RecruiterProfile) args[0];
                            yield savedProfile;
                        }
                        case "toString" -> "InMemoryRecruiterProfileRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            return new RecruiterProfileService(profiles, users, companies);
        }
    }

    /** Test transaction manager models rollback of the persistent role value on a failed unit of work. */
    private static final class RoleRollbackTransactionManager implements PlatformTransactionManager {
        private final User user;
        private UserRole beforeTransaction;

        private RoleRollbackTransactionManager(User user) { this.user = user; }

        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            beforeTransaction = user.getRole();
            return new SimpleTransactionStatus();
        }

        @Override
        public void commit(TransactionStatus status) { }

        @Override
        public void rollback(TransactionStatus status) {
            try {
                Field role = User.class.getDeclaredField("role");
                role.setAccessible(true);
                role.set(user, beforeTransaction);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }
}
