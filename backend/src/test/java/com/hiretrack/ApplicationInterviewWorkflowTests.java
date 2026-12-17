package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import com.hiretrack.dto.request.ApplicationRequest;
import com.hiretrack.dto.request.ApplicationStatusRequest;
import com.hiretrack.dto.request.InterviewRequest;
import com.hiretrack.entity.*;
import com.hiretrack.repository.*;
import com.hiretrack.service.ApplicationService;
import com.hiretrack.service.InterviewService;
import com.hiretrack.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import com.hiretrack.exception.InvalidOperationException;

class ApplicationInterviewWorkflowTests {
    @Test
    void studentApplicationListUsesAuthenticatedStudentsProfileAndReturnsJobDetails() throws Exception {
        Fixture fixture = new Fixture();
        AtomicReference<Long> queriedStudentProfile = new AtomicReference<>();
        ApplicationService service = new ApplicationService(
                proxy(ApplicationRepository.class, Map.of("findAllByStudent_Id", args -> {
                    queriedStudentProfile.set((Long) args[0]);
                    return List.of(fixture.application);
                })),
                proxy(StudentProfileRepository.class, Map.of("findByUser_Id", args ->
                        Long.valueOf(51L).equals(args[0]) ? Optional.of(fixture.student) : Optional.empty())),
                proxy(RecruiterProfileRepository.class, Map.of()),
                proxy(JobRepository.class, Map.of()), notificationService());

        var result = service.findForStudent(51L);

        assertThat(queriedStudentProfile.get()).isEqualTo(fixture.student.getId());
        assertThat(result).singleElement().satisfies(application -> {
            assertThat(application.jobTitle()).isEqualTo("Analyst");
            assertThat(application.companyName()).isEqualTo("Company One");
            assertThat(application.jobStatus()).isEqualTo(JobStatus.OPEN);
        });
    }

    @Test
    void recruiterCanReadCandidateDetailsOnlyForOwnedCompanyJobs() throws Exception {
        Fixture fixture = new Fixture();
        ApplicationService service = new ApplicationService(
                proxy(ApplicationRepository.class, Map.of("findAllByJob_Id", args -> List.of(fixture.application))),
                proxy(StudentProfileRepository.class, Map.of()),
                proxy(RecruiterProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(fixture.recruiter))),
                proxy(JobRepository.class, Map.of("findById", args -> Optional.of(fixture.job))), notificationService());

        var result = service.findForRecruiter(91L, 71L);

        assertThat(result).singleElement().satisfies(application -> {
            assertThat(application.studentFullName()).isEqualTo("Candidate Name");
            assertThat(application.studentEmail()).isEqualTo("candidate@example.com");
            assertThat(application.department()).isEqualTo("Computing");
            assertThat(application.resumeUrl()).isNull();
            assertThat(application.resumeAvailable()).isTrue();
            assertThat(application.resumeFilename()).isEqualTo("resume.pdf");
        });

        Job otherCompanyJob = fixture.jobFor(fixture.otherCompany);
        Application otherApplication = fixture.applicationFor(otherCompanyJob);
        ApplicationService isolated = new ApplicationService(
                proxy(ApplicationRepository.class, Map.of("findAllByJob_Id", args -> List.of(otherApplication))),
                proxy(StudentProfileRepository.class, Map.of()),
                proxy(RecruiterProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(fixture.recruiter))),
                proxy(JobRepository.class, Map.of("findById", args -> Optional.of(otherCompanyJob))), notificationService());
        assertThatThrownBy(() -> isolated.findForRecruiter(91L, 72L)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void recruiterCannotScheduleInterviewForAnotherCompanyApplication() throws Exception {
        Fixture fixture = new Fixture();
        Application otherApplication = fixture.applicationFor(fixture.jobFor(fixture.otherCompany));
        AtomicReference<Interview> saved = new AtomicReference<>();
        InterviewService service = new InterviewService(
                proxy(InterviewRepository.class, Map.of("save", args -> { saved.set((Interview) args[0]); return args[0]; })),
                proxy(ApplicationRepository.class, Map.of("findById", args -> Optional.of(otherApplication))),
                proxy(RecruiterProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(fixture.recruiter))), notificationService());

        assertThatThrownBy(() -> service.createForRecruiter(91L,
                new InterviewRequest(73L, LocalDateTime.now().plusDays(1), InterviewMode.ONLINE, null, null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(saved.get()).isNull();
    }

    @Test
    void studentCanViewOwnInterviewsButCannotViewAnotherStudentsInterview() throws Exception {
        Fixture fixture = new Fixture();
        Interview interview = new Interview(fixture.application, LocalDateTime.now().plusDays(1), InterviewMode.PHONE);
        setId(interview, 81L);
        InterviewService service = new InterviewService(
                proxy(InterviewRepository.class, Map.of("findAllByApplication_Id", args -> List.of(interview))),
                proxy(ApplicationRepository.class, Map.of("findById", args -> Optional.of(fixture.application))),
                proxy(RecruiterProfileRepository.class, Map.of()), notificationService());

        assertThat(service.findForUser(51L, UserRole.STUDENT, 73L)).hasSize(1);
        assertThatThrownBy(() -> service.findForUser(52L, UserRole.STUDENT, 73L))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void successfulApplicationCreatesServerSideRecruiterNotification() throws Exception {
        Fixture fixture = new Fixture();
        AtomicReference<Notification> savedNotification = new AtomicReference<>();
        NotificationService notifications = new NotificationService(
                proxy(NotificationRepository.class, Map.of("save", args -> {
                    savedNotification.set((Notification) args[0]);
                    return args[0];
                })),
                proxy(UserRepository.class, Map.of("findById", args -> Optional.of(fixture.recruiterUser))));
        ApplicationService service = new ApplicationService(
                proxy(ApplicationRepository.class, Map.of(
                        "existsByStudent_IdAndJob_Id", args -> false,
                        "save", args -> args[0])),
                proxy(StudentProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(fixture.student))),
                proxy(RecruiterProfileRepository.class, Map.of(
                        "findAllByCompany_Id", args -> List.of(fixture.recruiter))),
                proxy(JobRepository.class, Map.of("findById", args -> Optional.of(fixture.job))), notifications,
                proxy(StudentVerificationRequestRepository.class, Map.of(
                        "findFirstByStudentProfile_User_IdOrderBySubmittedAtDescIdDesc",
                        args -> Optional.of(verifiedRequest(fixture.student)) )));

        service.applyForStudent(51L, new ApplicationRequest(71L, null));

        assertThat(savedNotification.get()).isNotNull();
        assertThat(savedNotification.get().getUser().getId()).isEqualTo(91L);
        assertThat(savedNotification.get().getTitle()).isEqualTo("New job application");
    }

    @Test
    void successfulInterviewSchedulingCreatesStudentNotification() throws Exception {
        Fixture fixture = new Fixture();
        AtomicReference<Notification> savedNotification = new AtomicReference<>();
        NotificationService notifications = new NotificationService(
                proxy(NotificationRepository.class, Map.of("save", args -> {
                    savedNotification.set((Notification) args[0]);
                    return args[0];
                })),
                proxy(UserRepository.class, Map.of("findById", args -> Optional.of(fixture.studentUser))));
        InterviewService service = new InterviewService(
                proxy(InterviewRepository.class, Map.of("save", args -> args[0])),
                proxy(ApplicationRepository.class, Map.of("findById", args -> Optional.of(fixture.application))),
                proxy(RecruiterProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(fixture.recruiter))),
                notifications);

        service.createForRecruiter(91L, new InterviewRequest(73L, LocalDateTime.now().plusDays(1),
                InterviewMode.ONLINE, "https://example.test/meeting", null));

        assertThat(savedNotification.get()).isNotNull();
        assertThat(savedNotification.get().getUser().getId()).isEqualTo(51L);
        assertThat(savedNotification.get().getTitle()).isEqualTo("Interview scheduled");
    }

    @Test
    void recruiterCanAdvanceOwnedApplicationAndStudentIsNotified() throws Exception {
        Fixture fixture = new Fixture();
        setId(fixture.application, 73L);
        AtomicReference<Notification> savedNotification = new AtomicReference<>();
        NotificationService notifications = new NotificationService(
                proxy(NotificationRepository.class, Map.of("save", args -> {
                    savedNotification.set((Notification) args[0]);
                    return args[0];
                })),
                proxy(UserRepository.class, Map.of("findById", args -> Optional.of(fixture.studentUser))));
        ApplicationService service = new ApplicationService(
                proxy(ApplicationRepository.class, Map.of("findById", args -> Optional.of(fixture.application),
                        "save", args -> args[0])),
                proxy(StudentProfileRepository.class, Map.of()),
                proxy(RecruiterProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(fixture.recruiter))),
                proxy(JobRepository.class, Map.of()), notifications);

        var result = service.changeStatusForRecruiter(91L, 73L,
                new ApplicationStatusRequest(ApplicationStatus.UNDER_REVIEW));

        assertThat(result.applicationStatus()).isEqualTo(ApplicationStatus.UNDER_REVIEW);
        assertThat(fixture.application.getApplicationStatus()).isEqualTo(ApplicationStatus.UNDER_REVIEW);
        assertThat(savedNotification.get().getUser().getId()).isEqualTo(51L);
        assertThat(savedNotification.get().getTitle()).isEqualTo("Application status updated");
    }

    @Test
    void invalidApplicationTransitionIsRejectedWithoutSavingOrNotifying() throws Exception {
        Fixture fixture = new Fixture();
        setId(fixture.application, 73L);
        AtomicReference<Application> savedApplication = new AtomicReference<>();
        ApplicationService service = new ApplicationService(
                proxy(ApplicationRepository.class, Map.of("findById", args -> Optional.of(fixture.application),
                        "save", args -> { savedApplication.set((Application) args[0]); return args[0]; })),
                proxy(StudentProfileRepository.class, Map.of()),
                proxy(RecruiterProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(fixture.recruiter))),
                proxy(JobRepository.class, Map.of()), notificationService());

        assertThatThrownBy(() -> service.changeStatusForRecruiter(91L, 73L,
                new ApplicationStatusRequest(ApplicationStatus.SELECTED)))
                .isInstanceOf(InvalidOperationException.class);
        assertThat(savedApplication.get()).isNull();
        assertThat(fixture.application.getApplicationStatus()).isEqualTo(ApplicationStatus.APPLIED);
    }

    @Test
    void recruiterCannotUpdateApplicationForAnotherCompany() throws Exception {
        Fixture fixture = new Fixture();
        Application otherApplication = fixture.applicationFor(fixture.jobFor(fixture.otherCompany));
        setId(otherApplication, 74L);
        AtomicReference<Application> savedApplication = new AtomicReference<>();
        ApplicationService service = new ApplicationService(
                proxy(ApplicationRepository.class, Map.of("findById", args -> Optional.of(otherApplication),
                        "save", args -> { savedApplication.set((Application) args[0]); return args[0]; })),
                proxy(StudentProfileRepository.class, Map.of()),
                proxy(RecruiterProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(fixture.recruiter))),
                proxy(JobRepository.class, Map.of()), notificationService());

        assertThatThrownBy(() -> service.changeStatusForRecruiter(91L, 74L,
                new ApplicationStatusRequest(ApplicationStatus.UNDER_REVIEW)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(savedApplication.get()).isNull();
    }

    private static final class Fixture {
        private final Company company = company(1L, "Company One");
        private final Company otherCompany = company(2L, "Company Two");
        private final User studentUser = user(51L, "Candidate Name", "candidate@example.com", UserRole.STUDENT);
        private final User recruiterUser = user(91L, "Recruiter Name", "recruiter@example.com", UserRole.RECRUITER);
        private final StudentProfile student = new StudentProfile(studentUser);
        private final RecruiterProfile recruiter = new RecruiterProfile(recruiterUser, company, "HR");
        private final Job job = jobFor(company);
        private final Application application;

        private Fixture() throws Exception {
            setId(student, 61L);
            student.updateProfile("REG-61", "Computing", 2027, new BigDecimal("8.25"), null, null);
            student.replaceResume("00000000-0000-0000-0000-000000000020", "resume.pdf", "application/pdf", 100L, "a".repeat(64));
            setId(recruiter, 91L);
            application = applicationFor(job);
        }

        private Job jobFor(Company owner) {
            Job result = new Job(owner, "Analyst", "Role details", EmploymentType.FULL_TIME);
            result.changeStatus(JobStatus.OPEN);
            return result;
        }

        private Application applicationFor(Job targetJob) {
            return new Application(student, targetJob, "https://example.test/resume");
        }
    }

    private static Company company(long id, String name) {
        Company company = new Company(name);
        setId(company, id);
        return company;
    }

    private static NotificationService notificationService() {
        return new NotificationService(
                proxy(NotificationRepository.class, Map.of("save", args -> args[0])),
                proxy(UserRepository.class, Map.of("findById", args -> Optional.empty())));
    }

    private static StudentVerificationRequest verifiedRequest(StudentProfile student) {
        student.changeProfileCategory(ProfileCategory.CURRENT_STUDENT);
        LocalDateTime emailVerifiedAt = LocalDateTime.now().plusSeconds(1);
        StudentVerificationDocument document = new StudentVerificationDocument(VerificationDocumentType.COLLEGE_ID,
                "00000000-0000-0000-0000-000000000001", "college-id.pdf", "application/pdf", 8L, "a".repeat(64));
        StudentVerificationRequest request = new StudentVerificationRequest(student, ProfileCategory.CURRENT_STUDENT,
                "Example University", student.getUser().getEmail(), "REG-61", "Computing", 2027,
                emailVerifiedAt, List.of(document));
        User admin = user(2L, "Admin", "admin@example.com", UserRole.ADMIN);
        request.recordReview(admin, StudentVerificationStatus.VERIFIED, emailVerifiedAt.plusSeconds(1), null);
        return request;
    }

    private static User user(long id, String name, String email, UserRole role) {
        User user = new User(name, email, "encoded", role);
        setId(user, id);
        return user;
    }

    private static void setId(Object entity, long id) {
        setField(entity, "id", id);
    }

    private static void setField(Object entity, String name, Object value) {
        try {
            Field field = entity.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(entity, value);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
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
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == long.class) return 0L;
            throw new UnsupportedOperationException(method.getName());
        });
    }
}
