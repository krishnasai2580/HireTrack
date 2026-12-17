package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.concurrent.atomic.AtomicReference;

import com.hiretrack.dto.response.AdminApplicationResponse;
import com.hiretrack.dto.response.AdminDashboardResponse;
import com.hiretrack.entity.*;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.repository.*;
import com.hiretrack.service.AdminManagementService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class AdminManagementServiceTests {
    @Test
    void dashboardReturnsCountQueriesWithoutLoadingTables() {
        AdminManagementService service = serviceWithCounts(5, 2, 11, 3, 6, 2, 14, 9, 21, 4);

        AdminDashboardResponse stats = service.dashboard();

        assertThat(stats.totalStudents()).isEqualTo(5);
        assertThat(stats.totalRecruiters()).isEqualTo(2);
        assertThat(stats.totalCompanies()).isEqualTo(11);
        assertThat(stats.pendingCompanies()).isEqualTo(3);
        assertThat(stats.verifiedCompanies()).isEqualTo(6);
        assertThat(stats.rejectedCompanies()).isEqualTo(2);
        assertThat(stats.totalJobs()).isEqualTo(14);
        assertThat(stats.openJobs()).isEqualTo(9);
        assertThat(stats.totalApplications()).isEqualTo(21);
        assertThat(stats.totalInterviews()).isEqualTo(4);
    }

    @Test
    void emptyDatabaseProducesZeroStatistics() {
        AdminDashboardResponse stats = serviceWithCounts(0, 0, 0, 0, 0, 0, 0, 0, 0, 0).dashboard();
        assertThat(stats).isEqualTo(new AdminDashboardResponse(0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
    }

    @Test
    void managementListingsMapToSafeDtosAndHonorPagingAndSorting() throws Exception {
        Fixture fixture = new Fixture();
        Pageable requested = PageRequest.of(1, 150, Sort.by(Sort.Direction.DESC, "email"));

        var students = fixture.service().students(requested);
        assertThat(students.content()).hasSize(1);
        assertThat(students.content().get(0).email()).isEqualTo("student@example.com");
        assertThat(students.content().get(0).role()).isEqualTo(UserRole.STUDENT);
        assertThat(students.content().get(0).toString()).doesNotContain("never-return-this-hash");
        assertThat(students.page()).isEqualTo(1);
        assertThat(students.size()).isEqualTo(100);
        assertThat(students.totalElements()).isEqualTo(101);
        assertThat(fixture.userPageable.get().getPageNumber()).isEqualTo(1);
        assertThat(fixture.userPageable.get().getPageSize()).isEqualTo(100);
        assertThat(fixture.userPageable.get().getSort().getOrderFor("email").getDirection())
                .isEqualTo(Sort.Direction.DESC);

        var recruiters = fixture.service().recruiters(PageRequest.of(0, 20));
        assertThat(recruiters.content().get(0).userId()).isEqualTo(7);
        assertThat(recruiters.content().get(0).companyId()).isEqualTo(2);
        assertThat(recruiters.content().get(0).designation()).isEqualTo("HR Manager");

        var companies = fixture.service().companies(PageRequest.of(0, 20));
        assertThat(companies.content().get(0).companyName()).isEqualTo("HireTrack Co");

        var jobs = fixture.service().jobs(PageRequest.of(0, 20));
        assertThat(jobs.content().get(0).title()).isEqualTo("Engineer");
        assertThat(jobs.content().get(0).companyId()).isEqualTo(2);

        var applications = fixture.service().applications(PageRequest.of(0, 20));
        AdminApplicationResponse application = applications.content().get(0);
        assertThat(application.studentProfileId()).isEqualTo(12);
        assertThat(application.jobId()).isEqualTo(9);
        assertThat(AdminApplicationResponse.class.getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .doesNotContain("resumeUrl", "passwordHash");
    }

    @Test
    void listingRejectsUnsupportedSortProperties() {
        assertThatThrownBy(() -> new Fixture().service()
                .companies(PageRequest.of(0, 20, Sort.by("passwordHash"))))
                .isInstanceOf(InvalidOperationException.class);
    }

    private static AdminManagementService serviceWithCounts(long students, long recruiters, long companies,
            long pending, long verified, long rejected, long jobs, long openJobs, long applications, long interviews) {
        UserRepository users = proxy(UserRepository.class, Map.of(
                "countByRole", args -> (UserRole) args[0] == UserRole.STUDENT ? students : recruiters));
        CompanyRepository companyRepo = proxy(CompanyRepository.class, Map.of(
                "count", args -> companies,
                "countByVerificationStatus", args -> switch ((VerificationStatus) args[0]) {
                    case PENDING -> pending;
                    case VERIFIED -> verified;
                    case REJECTED -> rejected;
                }));
        JobRepository jobRepo = proxy(JobRepository.class, Map.of(
                "count", args -> jobs,
                "countByJobStatus", args -> (JobStatus) args[0] == JobStatus.OPEN ? openJobs : 0L));
        ApplicationRepository applicationRepo = proxy(ApplicationRepository.class, Map.of("count", args -> applications));
        InterviewRepository interviewRepo = proxy(InterviewRepository.class, Map.of("count", args -> interviews));
        RecruiterProfileRepository recruiterRepo = proxy(RecruiterProfileRepository.class, Map.of());
        return new AdminManagementService(users, recruiterRepo, companyRepo, jobRepo, applicationRepo, interviewRepo);
    }

    private static <T> T proxy(Class<T> type, Map<String, Function<Object[], Object>> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Function<Object[], Object> answer = answers.get(method.getName());
            if (answer != null) return answer.apply(args == null ? new Object[0] : args);
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> "InMemory" + type.getSimpleName();
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                };
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static final class Fixture {
        private final User student;
        private final User recruiter;
        private final Company company;
        private final Job job;
        private final Application application;
        private final RecruiterProfile profile;
        private final StudentProfile studentProfile;
        private final AtomicReference<Pageable> userPageable = new AtomicReference<>();

        private Fixture() throws Exception {
            student = user(4, "Student", UserRole.STUDENT);
            recruiter = user(7, "Recruiter", UserRole.RECRUITER);
            company = new Company("HireTrack Co"); setId(company, 2);
            company.changeVerificationStatus(VerificationStatus.VERIFIED);
            profile = new RecruiterProfile(recruiter, company, "HR Manager"); setId(profile, 8);
            job = new Job(company, "Engineer", "Engineering role", EmploymentType.FULL_TIME); setId(job, 9);
            job.changeStatus(JobStatus.OPEN);
            studentProfile = new StudentProfile(student); setId(studentProfile, 12);
            application = new Application(studentProfile, job, "sensitive-resume-url"); setId(application, 17);
        }

        private AdminManagementService service() {
            UserRepository users = proxy(UserRepository.class, Map.of(
                    "findAllByRole", args -> {
                        userPageable.set((Pageable) args[1]);
                        return new PageImpl<>(List.of(student), (Pageable) args[1], 101);
                    },
                    "countByRole", args -> 0L));
            RecruiterProfileRepository recruiterRepo = proxy(RecruiterProfileRepository.class,
                    Map.of("findAll", args -> page(List.of(profile), args[0])));
            CompanyRepository companyRepo = proxy(CompanyRepository.class,
                    Map.of("findAll", args -> page(List.of(company), args[0])));
            JobRepository jobRepo = proxy(JobRepository.class,
                    Map.of("findAll", args -> page(List.of(job), args[0])));
            ApplicationRepository applicationRepo = proxy(ApplicationRepository.class,
                    Map.of("findAll", args -> page(List.of(application), args[0])));
            InterviewRepository interviewRepo = proxy(InterviewRepository.class, Map.of());
            return new AdminManagementService(users, recruiterRepo, companyRepo, jobRepo, applicationRepo, interviewRepo);
        }

        private static Page<?> page(List<?> content, Object pageable) {
            return new PageImpl<>(content, (Pageable) pageable, content.size());
        }
    }

    private static User user(long id, String fullName, UserRole role) throws Exception {
        User user = new User(fullName, fullName.toLowerCase() + "@example.com", "never-return-this-hash", role);
        setId(user, id);
        return user;
    }

    private static void setId(Object entity, long id) throws Exception {
        Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }
}
