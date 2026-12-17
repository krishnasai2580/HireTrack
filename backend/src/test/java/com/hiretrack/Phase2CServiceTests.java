package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import com.hiretrack.dto.request.ApplicationRequest;
import com.hiretrack.dto.request.UserRegistrationRequest;
import com.hiretrack.dto.response.UserResponse;
import com.hiretrack.entity.*;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.exception.PasswordEncodingUnavailableException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.*;
import com.hiretrack.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

class Phase2CServiceTests {

    @Test
    void registrationRequestValidationRejectsInvalidEmailAndShortPassword() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            var invalid = new UserRegistrationRequest("Name", "not-an-email", "short", null);
            assertThat(validator.validate(invalid)).hasSize(2);
        }
    }

    @Test
    void profileAndJobDtoValidationRejectNegativeCgpaAndInvalidIds() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            var student = new com.hiretrack.dto.request.StudentProfileRequest(null, null, null,
                    new java.math.BigDecimal("-0.01"), null, null);
            var job = new com.hiretrack.dto.request.JobRequest(0L, "Title", "Description", null,
                    EmploymentType.FULL_TIME, null, null, null);
            assertThat(validator.validate(student)).hasSize(1);
            assertThat(validator.validate(job)).hasSize(1);
        }
    }

    @Test
    void registrationRequestStringRepresentationRedactsPassword() {
        var request = new UserRegistrationRequest("Name", "user@example.com", "very-secret-password", null);
        assertThat(request.toString()).doesNotContain("very-secret-password").contains("[REDACTED]");
    }

    @Test
    void userResponseDoesNotDefinePasswordOrPasswordHashFields() {
        assertThat(UserResponse.class.getRecordComponents()).extracting(java.lang.reflect.RecordComponent::getName)
                .doesNotContain("password", "passwordHash");
    }

    @Test
    void registrationRejectsDuplicateEmailBeforeRequestingEncoder() {
        UserRepository users = fake(UserRepository.class, Map.of("existsByEmailIgnoreCase", args -> true));
        ObjectProvider<PasswordEncoder> encoders = encoderProvider(null);
        UserService service = new UserService(users, encoders);
        var request = new UserRegistrationRequest("Example User", "existing@example.com", "a-strong-password", null);
        assertThatThrownBy(() -> service.register(request)).isInstanceOf(ConflictException.class);
    }

    @Test
    void registrationUsesEncoderOutputAndFailsWhenEncoderIsMissing() {
        final User[] saved = new User[1];
        UserRepository users = fake(UserRepository.class, Map.of(
                "existsByEmailIgnoreCase", args -> false,
                "save", args -> { saved[0] = (User) args[0]; return saved[0]; }));
        PasswordEncoder encoder = (PasswordEncoder) Proxy.newProxyInstance(PasswordEncoder.class.getClassLoader(),
                new Class<?>[]{PasswordEncoder.class}, (proxy, method, args) -> method.getName().equals("encode") ? "safe-one-way-hash" : false);
        UserService service = new UserService(users, encoderProvider(encoder));
        var request = new UserRegistrationRequest("Example User", "new@example.com", "a-strong-password", "555");

        UserResponse response = service.register(request);
        assertThat(response.email()).isEqualTo("new@example.com");
        assertThat(saved[0].getPasswordHash()).isEqualTo("safe-one-way-hash");
        assertThat(saved[0].getRole()).isEqualTo(UserRole.STUDENT);

        UserService unconfigured = new UserService(users, encoderProvider(null));
        assertThatThrownBy(() -> unconfigured.register(request)).isInstanceOf(PasswordEncodingUnavailableException.class);
    }

    @Test
    void studentProfileReportsMissingUser() {
        StudentProfileRepository profiles = fake(StudentProfileRepository.class, Map.of("findByUser_Id", args -> Optional.empty()));
        UserRepository users = fake(UserRepository.class, Map.of("findById", args -> Optional.empty()));
        StudentProfileService service = new StudentProfileService(profiles, users);
        assertThatThrownBy(() -> service.create(12L, new com.hiretrack.dto.request.StudentProfileRequest(null, null, null, null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void jobServiceReportsMissingCompany() {
        JobRepository jobs = fake(JobRepository.class, Map.of());
        RecruiterProfileRepository recruiters = fake(RecruiterProfileRepository.class,
                Map.of("findByUser_Id", args -> Optional.empty()));
        JobService service = new JobService(jobs, recruiters);
        var request = new com.hiretrack.dto.request.JobRequest(5L, "Developer", "Role", null,
                EmploymentType.FULL_TIME, null, null, null);
        assertThatThrownBy(() -> service.createForRecruiter(5L, request)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void applicationPreventsDuplicateStudentJobPair() throws Exception {
        StudentProfile student = new StudentProfile(new User("Student", "s@example.com", "hash", UserRole.STUDENT));
        setId(student, 3L);
        Company company = new Company("Example"); setId(company, 1L);
        Job job = new Job(company, "Developer", "Role", EmploymentType.FULL_TIME); setId(job, 8L);
        job.changeStatus(JobStatus.OPEN);
        StudentProfileRepository students = fake(StudentProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(student)));
        JobRepository jobs = fake(JobRepository.class, Map.of("findById", args -> Optional.of(job)));
        ApplicationRepository applications = fake(ApplicationRepository.class, Map.of("existsByStudent_IdAndJob_Id", args -> true));
        ApplicationService service = new ApplicationService(applications, students,
                fake(RecruiterProfileRepository.class, Map.of()), jobs, testNotificationService(), verificationRepository(student));
        assertThatThrownBy(() -> service.applyForStudent(7L, new ApplicationRequest(8L, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void successfulApplicationMapsIdsAndInitialStatusIntoResponse() throws Exception {
        StudentProfile student = new StudentProfile(new User("Student", "s@example.com", "hash", UserRole.STUDENT)); setId(student, 3L);
        student.replaceResume("00000000-0000-0000-0000-000000000010", "resume.pdf", "application/pdf", 100L, "a".repeat(64));
        Company company = new Company("Example"); setId(company, 1L);
        Job job = new Job(company, "Developer", "Role", EmploymentType.FULL_TIME); setId(job, 8L);
        job.changeStatus(JobStatus.OPEN);
        StudentProfileRepository students = fake(StudentProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(student)));
        JobRepository jobs = fake(JobRepository.class, Map.of("findById", args -> Optional.of(job)));
        ApplicationRepository applications = fake(ApplicationRepository.class, Map.of("existsByStudent_IdAndJob_Id", args -> false));
        RecruiterProfileRepository recruiters = fake(RecruiterProfileRepository.class,
                Map.of("findAllByCompany_Id", args -> java.util.List.of()));
        var response = new ApplicationService(applications, students, recruiters, jobs, testNotificationService(), verificationRepository(student))
                .applyForStudent(7L, new ApplicationRequest(8L, "resume.pdf"));
        assertThat(response.studentProfileId()).isEqualTo(3L);
        assertThat(response.jobId()).isEqualTo(8L);
        assertThat(response.applicationStatus()).isEqualTo(ApplicationStatus.APPLIED);
    }

    @Test
    void applicationChecksMissingStudentMissingJobAndOpenStatus() throws Exception {
        ApplicationRepository applicationRepo = fake(ApplicationRepository.class, Map.of());
        StudentProfileRepository missingStudentRepo = fake(StudentProfileRepository.class, Map.of("findByUser_Id", args -> Optional.empty()));
        JobRepository emptyJobRepo = fake(JobRepository.class, Map.of());
        RecruiterProfileRepository recruiters = fake(RecruiterProfileRepository.class, Map.of());
        ApplicationService missingStudentService = new ApplicationService(applicationRepo, missingStudentRepo, recruiters, emptyJobRepo, testNotificationService());
        assertThatThrownBy(() -> missingStudentService.applyForStudent(2L, new ApplicationRequest(4L, null)))
                .isInstanceOf(ResourceNotFoundException.class);

        StudentProfile student = new StudentProfile(new User("Student", "s@example.com", "hash", UserRole.STUDENT)); setId(student, 2L);
        StudentProfileRepository studentRepo = fake(StudentProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(student)));
        JobRepository missingJobRepo = fake(JobRepository.class, Map.of("findById", args -> Optional.empty()));
        ApplicationService missingJobService = new ApplicationService(applicationRepo, studentRepo, recruiters, missingJobRepo, testNotificationService(), verificationRepository(student));
        assertThatThrownBy(() -> missingJobService.applyForStudent(2L, new ApplicationRequest(4L, null)))
                .isInstanceOf(ResourceNotFoundException.class);

        Company company = new Company("Example"); setId(company, 1L);
        Job closed = new Job(company, "Developer", "Role", EmploymentType.FULL_TIME); setId(closed, 4L);
        closed.changeStatus(JobStatus.CLOSED);
        ApplicationRepository duplicateCheck = fake(ApplicationRepository.class, Map.of("existsByStudent_IdAndJob_Id", args -> false));
        JobRepository closedJobRepo = fake(JobRepository.class, Map.of("findById", args -> Optional.of(closed)));
        ApplicationService closedJobService = new ApplicationService(duplicateCheck, studentRepo, recruiters, closedJobRepo, testNotificationService(), verificationRepository(student));
        assertThatThrownBy(() -> closedJobService.applyForStudent(2L, new ApplicationRequest(4L, null)))
                .isInstanceOf(InvalidOperationException.class);
    }
    @Test
    void applicationRejectsPastDeadline() throws Exception {
        StudentProfile student = new StudentProfile(new User("Student", "s@example.com", "hash", UserRole.STUDENT)); setId(student, 2L);
        Company company = new Company("Example"); setId(company, 1L);
        Job job = new Job(company, "Developer", "Role", EmploymentType.FULL_TIME); setId(job, 4L);
        job.changeStatus(JobStatus.OPEN);
        job.updateDetails("Developer", "Role", null, EmploymentType.FULL_TIME, null, null, LocalDateTime.now().minusMinutes(1));
        ApplicationRepository applications = fake(ApplicationRepository.class, Map.of("existsByStudent_IdAndJob_Id", args -> false));
        StudentProfileRepository students = fake(StudentProfileRepository.class, Map.of("findByUser_Id", args -> Optional.of(student)));
        JobRepository jobs = fake(JobRepository.class, Map.of("findById", args -> Optional.of(job)));
        assertThatThrownBy(() -> new ApplicationService(applications, students, fake(RecruiterProfileRepository.class, Map.of()), jobs, testNotificationService(), verificationRepository(student))
                .applyForStudent(2L, new ApplicationRequest(4L, null)))
                .isInstanceOf(InvalidOperationException.class);
    }

    @Test
    void interviewAndNotificationServicesRequireExistingParents() throws Exception {
        InterviewRepository interviews = fake(InterviewRepository.class, Map.of());
        ApplicationRepository applications = fake(ApplicationRepository.class, Map.of("findById", args -> Optional.empty()));
        Company company = new Company("Example"); setId(company, 1L);
        User recruiterUser = new User("Recruiter", "r@example.com", "hash", UserRole.RECRUITER); setId(recruiterUser, 9L);
        RecruiterProfile profile = new RecruiterProfile(recruiterUser, company, null);
        RecruiterProfileRepository recruiterProfiles = fake(RecruiterProfileRepository.class,
                Map.of("findByUser_Id", args -> Optional.of(profile)));
        InterviewService interviewService = new InterviewService(interviews, applications, recruiterProfiles, testNotificationService());
        var interviewRequest = new com.hiretrack.dto.request.InterviewRequest(22L, LocalDateTime.now().plusDays(2), InterviewMode.ONLINE, null, null);
        assertThatThrownBy(() -> interviewService.createForRecruiter(9L, interviewRequest))
                .isInstanceOf(ResourceNotFoundException.class);

        NotificationRepository notifications = fake(NotificationRepository.class, Map.of());
        UserRepository users = fake(UserRepository.class, Map.of("findById", args -> Optional.empty()));
        NotificationService notificationService = new NotificationService(notifications, users);
        assertThatThrownBy(() -> notificationService.create(new com.hiretrack.dto.request.NotificationRequest(7L, "Title", "Message")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private static ObjectProvider<PasswordEncoder> encoderProvider(PasswordEncoder encoder) {
        return (ObjectProvider<PasswordEncoder>) Proxy.newProxyInstance(ObjectProvider.class.getClassLoader(),
                new Class<?>[]{ObjectProvider.class}, (proxy, method, args) -> method.getName().equals("getIfAvailable") ? encoder : null);
    }

    private static StudentVerificationRequestRepository verificationRepository(StudentProfile student) {
        student.changeProfileCategory(ProfileCategory.CURRENT_STUDENT);
        LocalDateTime verifiedAt = LocalDateTime.now().plusSeconds(1);
        StudentVerificationDocument document = new StudentVerificationDocument(VerificationDocumentType.COLLEGE_ID,
                "00000000-0000-0000-0000-000000000002", "college-id.pdf", "application/pdf", 10L, "b".repeat(64));
        StudentVerificationRequest request = new StudentVerificationRequest(student, ProfileCategory.CURRENT_STUDENT,
                "Example University", student.getUser().getEmail(), "REG-1", "Engineering", 2027,
                verifiedAt, java.util.List.of(document));
        User admin = new User("Admin", "admin@example.com", "encoded", UserRole.ADMIN);
        request.recordReview(admin, StudentVerificationStatus.VERIFIED, verifiedAt.plusSeconds(1), null);
        return fake(StudentVerificationRequestRepository.class, Map.of(
                "findFirstByStudentProfile_User_IdOrderBySubmittedAtDescIdDesc", args -> Optional.of(request)));
    }

    private static NotificationService testNotificationService() {
        NotificationRepository notifications = fake(NotificationRepository.class, Map.of());
        UserRepository users = fake(UserRepository.class, Map.of("findById", args -> Optional.empty()));
        return new NotificationService(notifications, users);
    }

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> repositoryType, Map<String, Function<Object[], Object>> answers) {
        return (T) Proxy.newProxyInstance(repositoryType.getClassLoader(), new Class<?>[]{repositoryType}, (proxy, method, args) -> {
            Function<Object[], Object> answer = answers.get(method.getName());
            if (answer != null) return answer.apply(args == null ? new Object[0] : args);
            if (method.getName().equals("save")) return args[0];
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == long.class) return 0L;
            return null;
        });
    }

    private static void setId(Object entity, Long id) throws Exception {
        Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }
}
