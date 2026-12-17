package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import com.hiretrack.entity.Company;
import com.hiretrack.entity.EmploymentType;
import com.hiretrack.entity.Job;
import com.hiretrack.entity.JobStatus;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.ApplicationRepository;
import com.hiretrack.repository.InterviewRepository;
import com.hiretrack.repository.JobRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.service.RecruiterWorkspaceService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class RecruiterWorkspaceServiceTests {
    @Test
    void profileAndJobsAreResolvedFromAuthenticatedUserCompany() throws Exception {
        Fixture fixture = new Fixture();

        var profile = fixture.service().profile(42L);
        var jobs = fixture.service().jobs(42L, PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt")));

        assertThat(profile.userId()).isEqualTo(42L);
        assertThat(profile.company().companyName()).isEqualTo("Own Company");
        assertThat(jobs.content()).extracting("title").containsExactly("Owned role");
        assertThat(jobs.content().get(0).createdAt()).isEqualTo(fixture.createdAt);
        assertThat(fixture.requestedCompany.get()).isEqualTo(1L);
    }

    @Test
    void emptyCompanyJobsReturnEmptyPageAndMissingRecruiterProfileIsNotFound() throws Exception {
        Fixture fixture = new Fixture();
        fixture.noJobs = true;

        var page = fixture.service().jobs(42L, PageRequest.of(0, 10));

        assertThat(page.content()).isEmpty();
        assertThat(page.totalElements()).isZero();
        assertThatThrownBy(() -> fixture.service().dashboard(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("authenticated user");
    }

    @Test
    void dashboardUsesCompanyScopedCountsIncludingScheduledAndRescheduledInterviews() throws Exception {
        Fixture fixture = new Fixture();

        var dashboard = fixture.service().dashboard(42L);

        assertThat(dashboard.totalJobs()).isEqualTo(4);
        assertThat(dashboard.openJobs()).isEqualTo(2);
        assertThat(dashboard.totalApplications()).isEqualTo(7);
        assertThat(dashboard.upcomingInterviews()).isEqualTo(4);
        assertThat(fixture.countedCompany.get()).isEqualTo(1L);
        assertThat(fixture.countedInterviewFrom.get()).isAfter(LocalDateTime.now().minusMinutes(1));
    }

    @Test
    void unsupportedJobSortIsRejected() throws Exception {
        Fixture fixture = new Fixture();
        assertThatThrownBy(() -> fixture.service().jobs(42L, PageRequest.of(0, 20, Sort.by("passwordHash"))))
                .isInstanceOf(com.hiretrack.exception.InvalidOperationException.class);
    }

    private static final class Fixture {
        private final Company ownCompany;
        private final Company otherCompany;
        private final User user = new User("Recruiter", "recruiter@example.com", "encoded", UserRole.RECRUITER);
        private final RecruiterProfile recruiter;
        private final Job ownedJob;
        private final Job otherJob;
        private final LocalDateTime createdAt = LocalDateTime.of(2026, 1, 12, 9, 30);
        private final AtomicReference<Long> requestedCompany = new AtomicReference<>();
        private final AtomicReference<Long> countedCompany = new AtomicReference<>();
        private final AtomicReference<LocalDateTime> countedInterviewFrom = new AtomicReference<>();
        private boolean noJobs;

        private Fixture() throws Exception {
            ownCompany = company(1L, "Own Company");
            otherCompany = company(2L, "Other Company");
            setId(user, 42L);
            recruiter = new RecruiterProfile(user, ownCompany, "HR Manager");
            ownedJob = new Job(ownCompany, "Owned role", "Description", EmploymentType.FULL_TIME);
            setId(ownedJob, 10L);
            setField(ownedJob, "createdAt", createdAt);
            ownedJob.changeStatus(JobStatus.OPEN);
            otherJob = new Job(otherCompany, "Other role", "Description", EmploymentType.FULL_TIME);
            setId(otherJob, 11L);
        }

        private RecruiterWorkspaceService service() {
            RecruiterProfileRepository recruiterRepository = proxy(RecruiterProfileRepository.class, Map.of(
                    "findByUser_Id", args -> Long.valueOf(42L).equals(args[0]) ? Optional.of(recruiter) : Optional.empty()));
            JobRepository jobRepository = proxy(JobRepository.class, Map.of(
                    "findAllByCompany_Id", args -> {
                        Long companyId = (Long) args[0];
                        requestedCompany.set(companyId);
                        List<Job> matching = noJobs ? List.of()
                                : List.of(ownedJob, otherJob).stream().filter(job -> job.getCompany().getId().equals(companyId)).toList();
                        return new PageImpl<>(matching, (Pageable) args[1], matching.size());
                    },
                    "countByCompany_Id", args -> { countedCompany.set((Long) args[0]); return 4L; },
                    "countByCompany_IdAndJobStatus", args -> { countedCompany.set((Long) args[0]); return 2L; }));
            ApplicationRepository applicationRepository = proxy(ApplicationRepository.class,
                    Map.of("countByJob_Company_Id", args -> { countedCompany.set((Long) args[0]); return 7L; }));
            InterviewRepository interviewRepository = proxy(InterviewRepository.class, Map.of(
                    "countByApplication_Job_Company_IdAndInterviewStatusAndInterviewDateGreaterThanEqual", args -> {
                        countedCompany.set((Long) args[0]);
                        countedInterviewFrom.set((LocalDateTime) args[2]);
                        return args[1] == com.hiretrack.entity.InterviewStatus.SCHEDULED ? 3L : 1L;
                    }));
            return new RecruiterWorkspaceService(recruiterRepository, jobRepository, applicationRepository, interviewRepository);
        }
    }

    private static Company company(long id, String name) throws Exception {
        Company company = new Company(name);
        setId(company, id);
        return company;
    }

    private static void setId(Object entity, long id) throws Exception {
        Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }

    private static void setField(Object entity, String fieldName, Object value) throws Exception {
        Field field = entity.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(entity, value);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Map<String, Function<Object[], Object>> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Function<Object[], Object> answer = answers.get(method.getName());
            if (answer != null) return answer.apply(args == null ? new Object[0] : args);
            if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                case "toString" -> "Test" + type.getSimpleName();
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> null;
            };
            throw new UnsupportedOperationException(method.getName());
        });
    }
}
