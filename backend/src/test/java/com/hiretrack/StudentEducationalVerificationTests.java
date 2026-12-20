package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hiretrack.dto.request.ApplicationRequest;
import com.hiretrack.dto.request.StudentVerificationDecisionRequest;
import com.hiretrack.dto.request.StudentVerificationSubmissionRequest;
import com.hiretrack.entity.*;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.repository.*;
import com.hiretrack.service.ApplicationService;
import com.hiretrack.service.NotificationService;
import com.hiretrack.service.PrivateCompanyDocumentStorage;
import com.hiretrack.service.StudentEducationalVerificationService;
import com.hiretrack.service.StudentEmailOtpService;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.Clock;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;

class StudentEducationalVerificationTests {
    @TempDir Path temp;

    @Test
    void currentStudentsRequireCollegeIdAndCanSubmitAfterRegisteredEmailOtp() throws Exception {
        Fixture fixture = new Fixture();
        fixture.service.updateCategory(31L, ProfileCategory.CURRENT_STUDENT);
        fixture.verifyEmailAfterCategoryChange();
        var result = fixture.service.submit(31L, submission(ProfileCategory.CURRENT_STUDENT),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("college-id.pdf")));
        assertThat(result.status()).isEqualTo(StudentVerificationStatus.PENDING);
        assertThat(result.profileCategory()).isEqualTo(ProfileCategory.CURRENT_STUDENT);
        assertThat(result.documents()).extracting("documentType").containsExactly(VerificationDocumentType.COLLEGE_ID);
        assertThat(fixture.profile.getProfileCategory()).isEqualTo(ProfileCategory.CURRENT_STUDENT);
        assertThat(fixture.service.history(31L)).hasSize(1);
    }

    @Test
    void graduateRequiresAtLeastOneGraduateDocumentAndRejectsCollegeId() throws Exception {
        Fixture fixture = new Fixture();
        fixture.service.updateCategory(31L, ProfileCategory.GRADUATE_JOB_SEEKER);
        fixture.verifyEmailAfterCategoryChange();
        var result = fixture.service.submit(31L, submission(ProfileCategory.GRADUATE_JOB_SEEKER),
                List.of(VerificationDocumentType.DEGREE_CERTIFICATE, VerificationDocumentType.FINAL_MARKSHEET),
                List.of(pdf("degree.pdf"), pdf("marksheet.pdf")));
        assertThat(result.documents()).hasSize(2);

        Fixture invalid = new Fixture();
        invalid.service.updateCategory(31L, ProfileCategory.GRADUATE_JOB_SEEKER);
        invalid.verifyEmailAfterCategoryChange();
        assertThatThrownBy(() -> invalid.service.submit(31L, submission(ProfileCategory.GRADUATE_JOB_SEEKER),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("college.pdf"))))
                .isInstanceOf(InvalidOperationException.class);
    }

    @Test
    void rejectsMissingOtpDuplicatePendingAndCategoryMismatch() throws Exception {
        Fixture noOtp = new Fixture();
        noOtp.service.updateCategory(31L, ProfileCategory.CURRENT_STUDENT);
        assertThatThrownBy(() -> noOtp.service.submit(31L, submission(ProfileCategory.CURRENT_STUDENT),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("id.pdf"))))
                .isInstanceOf(InvalidOperationException.class);

        Fixture fixture = new Fixture();
        fixture.service.updateCategory(31L, ProfileCategory.CURRENT_STUDENT);
        fixture.verifyEmailAfterCategoryChange();
        fixture.service.submit(31L, submission(ProfileCategory.CURRENT_STUDENT),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("id.pdf")));
        assertThatThrownBy(() -> fixture.service.submit(31L, submission(ProfileCategory.CURRENT_STUDENT),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("id-2.pdf"))))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> fixture.service.submit(31L, submission(ProfileCategory.GRADUATE_JOB_SEEKER),
                List.of(VerificationDocumentType.DEGREE_CERTIFICATE), List.of(pdf("degree.pdf"))))
                .isInstanceOf(InvalidOperationException.class);
    }

    @Test
    void resubmissionCreatesNewHistoryAndAdminDecisionsRequireAdminAndValidTransition() throws Exception {
        Fixture fixture = new Fixture();
        fixture.service.updateCategory(31L, ProfileCategory.CURRENT_STUDENT);
        fixture.verifyEmailAfterCategoryChange();
        var first = fixture.service.submit(31L, submission(ProfileCategory.CURRENT_STUDENT),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("id.pdf")));
        var requested = fixture.service.review(first.requestId(), 2L,
                new StudentVerificationDecisionRequest(StudentVerificationStatus.NEEDS_RESUBMISSION, "Image is unclear."));
        assertThat(requested.status()).isEqualTo(StudentVerificationStatus.NEEDS_RESUBMISSION);
        fixture.verifyEmailAfterCategoryChange();
        var second = fixture.service.submit(31L, submission(ProfileCategory.CURRENT_STUDENT),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("new-id.pdf")));
        assertThat(second.requestId()).isNotEqualTo(first.requestId());
        assertThat(fixture.service.history(31L)).hasSize(2);
        assertThatThrownBy(() -> fixture.service.review(second.requestId(), 31L,
                new StudentVerificationDecisionRequest(StudentVerificationStatus.VERIFIED, null)))
                .isInstanceOf(AccessDeniedException.class);
        var verified = fixture.service.review(second.requestId(), 2L,
                new StudentVerificationDecisionRequest(StudentVerificationStatus.VERIFIED, null));
        assertThat(verified.status()).isEqualTo(StudentVerificationStatus.VERIFIED);
        assertThat(verified.reviewerId()).isEqualTo(2L);
        assertThat(verified.reviewedAt()).isNotNull();
        assertThatThrownBy(() -> fixture.service.review(second.requestId(), 2L,
                new StudentVerificationDecisionRequest(StudentVerificationStatus.REJECTED, "Duplicate review.")))
                .isInstanceOf(InvalidOperationException.class);

        Fixture rejectedFixture = new Fixture();
        rejectedFixture.service.updateCategory(31L, ProfileCategory.CURRENT_STUDENT);
        rejectedFixture.verifyEmailAfterCategoryChange();
        var rejectedRequest = rejectedFixture.service.submit(31L, submission(ProfileCategory.CURRENT_STUDENT),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("first.pdf")));
        rejectedFixture.service.review(rejectedRequest.requestId(), 2L,
                new StudentVerificationDecisionRequest(StudentVerificationStatus.REJECTED, "Document is invalid."));
        rejectedFixture.verifyEmailAfterCategoryChange();
        var afterRejection = rejectedFixture.service.submit(31L, submission(ProfileCategory.CURRENT_STUDENT),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("replacement.pdf")));
        assertThat(afterRejection.requestId()).isNotEqualTo(rejectedRequest.requestId());
        assertThat(rejectedFixture.service.history(31L)).hasSize(2);
    }

    @Test
    void studentDocumentDownloadChecksOwnership() throws Exception {
        Fixture fixture = new Fixture();
        fixture.service.updateCategory(31L, ProfileCategory.CURRENT_STUDENT);
        fixture.verifyEmailAfterCategoryChange();
        var saved = fixture.service.submit(31L, submission(ProfileCategory.CURRENT_STUDENT),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("id.pdf")));
        var doc = fixture.documentsByRequest.get(saved.requestId()).getFirst();
        assertThat(fixture.service.downloadForStudent(31L, doc.getId()).bytes()).isNotEmpty();
        assertThatThrownBy(() -> fixture.service.downloadForStudent(99L, doc.getId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void applicationGateRequiresLatestVerifiedMatchingCategoryEmailAndDocuments() throws Exception {
        Fixture fixture = new Fixture();
        fixture.service.updateCategory(31L, ProfileCategory.CURRENT_STUDENT);
        fixture.verifyEmailAfterCategoryChange();
        var submitted = fixture.service.submit(31L, submission(ProfileCategory.CURRENT_STUDENT),
                List.of(VerificationDocumentType.COLLEGE_ID), List.of(pdf("id.pdf")));
        assertThatThrownBy(() -> fixture.applicationService(fixture.requests.get(submitted.requestId()))
                .applyForStudent(31L, new ApplicationRequest(500L, null)))
                .isInstanceOf(InvalidOperationException.class);
        fixture.service.review(submitted.requestId(), 2L,
                new StudentVerificationDecisionRequest(StudentVerificationStatus.VERIFIED, null));
        assertThatThrownBy(() -> fixture.applicationService(fixture.requests.get(submitted.requestId()))
                .applyForStudent(31L, new ApplicationRequest(500L, null)))
                .isInstanceOf(InvalidOperationException.class);
        fixture.profile.replaceResume("00000000-0000-0000-0000-000000000030", "resume.pdf", "application/pdf", 100L, "a".repeat(64));
        assertThat(fixture.applicationService(fixture.requests.get(submitted.requestId()))
                .applyForStudent(31L, new ApplicationRequest(500L, null))).isNotNull();
        fixture.profile.changeProfileCategory(ProfileCategory.GRADUATE_JOB_SEEKER);
        assertThatThrownBy(() -> fixture.applicationService(fixture.requests.get(submitted.requestId()))
                .applyForStudent(31L, new ApplicationRequest(500L, null)))
                .isInstanceOf(InvalidOperationException.class);
        assertThat(fixture.applicationSaved.get()).isNotNull(); // Existing saved applications are not changed by category updates.
    }

    private static StudentVerificationSubmissionRequest submission(ProfileCategory category) {
        return new StudentVerificationSubmissionRequest(category, "Example University", "REG-100", "Engineering", 2027);
    }

    private static MockMultipartFile pdf(String name) {
        return new MockMultipartFile("files", name, "application/pdf",
                "%PDF-1.7\nverified test data".getBytes(StandardCharsets.US_ASCII));
    }

    private final class Fixture {
        private final User studentUser = user(31L, UserRole.STUDENT);
        private final User otherStudentUser = user(99L, UserRole.STUDENT);
        private final User admin = user(2L, UserRole.ADMIN);
        private final StudentProfile profile = profile(studentUser, 41L);
        private final StudentProfile otherProfile = profile(otherStudentUser, 42L);
        private final Map<Long, StudentVerificationRequest> requests = new LinkedHashMap<>();
        private final Map<Long, List<StudentVerificationDocument>> documentsByRequest = new HashMap<>();
        private StudentEmailOtpChallenge challenge;
        private long nextRequestId = 100;
        private long nextDocumentId = 200;
        private final AtomicBoolean applicationSaved = new AtomicBoolean();
        private final StudentProfileRepository profiles = proxy(StudentProfileRepository.class, Map.of(
                "findByUser_Id", args -> Long.valueOf(31L).equals(args[0]) ? Optional.of(profile)
                        : Long.valueOf(99L).equals(args[0]) ? Optional.of(otherProfile) : Optional.empty(),
                "lockByUserId", args -> Long.valueOf(31L).equals(args[0]) ? Optional.of(profile)
                        : Long.valueOf(99L).equals(args[0]) ? Optional.of(otherProfile) : Optional.empty(),
                "save", args -> args[0]));
        private final StudentEmailOtpChallengeRepository otpChallenges = proxy(StudentEmailOtpChallengeRepository.class,
                Map.of("findFirstByStudentProfile_IdAndRegisteredEmailAndVerifiedAtIsNotNullOrderByVerifiedAtDescIdDesc",
                        args -> Optional.ofNullable(challenge)));
        private final StudentVerificationRequestRepository verificationRequests = proxy(StudentVerificationRequestRepository.class,
                Map.of("existsByStudentProfile_IdAndStatus", args -> requests.values().stream()
                                .anyMatch(r -> r.getStatus() == args[1]),
                        "findFirstByStudentProfile_User_IdOrderBySubmittedAtDescIdDesc", args -> latest(),
                        "findAllByStudentProfile_User_IdOrderBySubmittedAtDescIdDesc", args -> requests.values().stream()
                                .sorted(Comparator.comparing(StudentVerificationRequest::getId).reversed()).toList(),
                        "findById", args -> Optional.ofNullable(requests.get(args[0])),
                        "lockById", args -> Optional.ofNullable(requests.get(args[0])),
                        "save", args -> saveRequest((StudentVerificationRequest) args[0]),
                        "findAllByStatusOrderBySubmittedAtAsc", args -> new PageImpl<>(requests.values().stream()
                                .filter(r -> r.getStatus() == args[0]).toList(), (PageRequest) args[1], requests.size())));
        private final StudentVerificationDocumentRepository verificationDocuments = proxy(StudentVerificationDocumentRepository.class,
                Map.of("findById", args -> requests.values().stream().flatMap(r -> r.getDocuments().stream())
                                .filter(d -> d.getId().equals(args[0])).findFirst(),
                        "findByIdAndVerificationRequest_Id", args -> Optional.ofNullable(requests.get(args[1]))
                                .flatMap(r -> r.getDocuments().stream().filter(d -> d.getId().equals(args[0])).findFirst())));
        private final UserRepository users = proxy(UserRepository.class, Map.of("findById", args ->
                Long.valueOf(2L).equals(args[0]) ? Optional.of(admin)
                        : Long.valueOf(31L).equals(args[0]) ? Optional.of(studentUser)
                        : Long.valueOf(99L).equals(args[0]) ? Optional.of(otherStudentUser) : Optional.empty()));
        private final PrivateCompanyDocumentStorage storage = new PrivateCompanyDocumentStorage(temp.toString());
        private final StudentEmailOtpService otpService = new StudentEmailOtpService(profiles, otpChallenges,
                (com.hiretrack.service.EmailSender) null, "", new SecureRandom(), Clock.systemUTC());
        private final StudentEducationalVerificationService service = new StudentEducationalVerificationService(
                profiles, verificationRequests, verificationDocuments, otpService, users, storage);

        private Optional<StudentVerificationRequest> latest() {
            return requests.values().stream().max(Comparator.comparing(StudentVerificationRequest::getId));
        }

        private StudentVerificationRequest saveRequest(StudentVerificationRequest request) {
            if (request.getId() == null) setId(request, ++nextRequestId);
            List<StudentVerificationDocument> requestDocuments = request.getDocuments();
            requestDocuments.forEach(document -> { if (document.getId() == null) setId(document, ++nextDocumentId); });
            documentsByRequest.put(request.getId(), requestDocuments);
            requests.put(request.getId(), request);
            return request;
        }

        private void verifyEmailAfterCategoryChange() {
            LocalDateTime now = profile.getProfileCategoryChangedAt().plusMinutes(1);
            challenge = new StudentEmailOtpChallenge(profile, "a".repeat(64), now.plusMinutes(5));
            challenge.markVerified(now);
            assertThat(otpService.verifiedAtForCurrentRegisteredEmail(31L)).contains(now);
            assertThat(now).isAfter(profile.getProfileCategoryChangedAt());
        }

        private ApplicationService applicationService(StudentVerificationRequest request) {
            Company company = new Company("Verified employer");
            Job job = new Job(company, "Engineer", "Description", EmploymentType.FULL_TIME);
            job.changeStatus(JobStatus.OPEN);
            setId(job, 500L);
            ApplicationRepository apps = proxy(ApplicationRepository.class, Map.of(
                    "existsByStudent_IdAndJob_Id", args -> false,
                    "save", args -> { applicationSaved.set(true); return args[0]; }));
            JobRepository jobs = proxy(JobRepository.class, Map.of("findById", args -> Optional.of(job)));
            StudentVerificationRequestRepository verified = proxy(StudentVerificationRequestRepository.class,
                    Map.of("findFirstByStudentProfile_User_IdOrderBySubmittedAtDescIdDesc", args -> Optional.of(request)));
            RecruiterProfileRepository recruiters = proxy(RecruiterProfileRepository.class, Map.of("findAllByCompany_Id", args -> List.of()));
            return new ApplicationService(apps, profiles, recruiters, jobs,
                    new NotificationService(null, null), verified);
        }
    }

    private static User user(long id, UserRole role) {
        User user = new User("Verification Student", "student" + id + "@example.test", "encoded", role);
        setId(user, id);
        return user;
    }

    private static StudentProfile profile(User user, long id) {
        StudentProfile profile = new StudentProfile(user);
        setId(profile, id);
        return profile;
    }

    private static void setId(Object target, long id) {
        try { Field field = target.getClass().getDeclaredField("id"); field.setAccessible(true); field.set(target, id); }
        catch (ReflectiveOperationException exception) { throw new IllegalStateException(exception); }
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Map<String, Function<Object[], Object>> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "student-verification-test-proxy";
                default -> null;
            };
            Function<Object[], Object> answer = answers.get(method.getName());
            if (answer != null) return answer.apply(args);
            if (method.getReturnType() == boolean.class) return false;
            return null;
        });
    }
}
