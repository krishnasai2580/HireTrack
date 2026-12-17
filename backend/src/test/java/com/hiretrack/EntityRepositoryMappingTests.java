package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.hiretrack.entity.*;
import com.hiretrack.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.parser.PartTree;

class EntityRepositoryMappingTests {

    @Test
    void eachEntityMapsToItsSchemaTable() {
        assertThat(User.class.getAnnotation(jakarta.persistence.Table.class).name()).isEqualTo("users");
        assertThat(StudentProfile.class.getAnnotation(jakarta.persistence.Table.class).name()).isEqualTo("student_profiles");
        assertThat(Company.class.getAnnotation(jakarta.persistence.Table.class).name()).isEqualTo("companies");
        assertThat(RecruiterProfile.class.getAnnotation(jakarta.persistence.Table.class).name()).isEqualTo("recruiter_profiles");
        assertThat(Job.class.getAnnotation(jakarta.persistence.Table.class).name()).isEqualTo("jobs");
        assertThat(JobSkill.class.getAnnotation(jakarta.persistence.Table.class).name()).isEqualTo("job_skills");
        assertThat(Application.class.getAnnotation(jakarta.persistence.Table.class).name()).isEqualTo("applications");
        assertThat(Interview.class.getAnnotation(jakarta.persistence.Table.class).name()).isEqualTo("interviews");
        assertThat(Notification.class.getAnnotation(jakarta.persistence.Table.class).name()).isEqualTo("notifications");
        assertThat(StudentVerificationRequest.class.getAnnotation(jakarta.persistence.Table.class).name())
                .isEqualTo("student_verification_requests");
        assertThat(StudentVerificationDocument.class.getAnnotation(jakarta.persistence.Table.class).name())
                .isEqualTo("student_verification_documents");
        assertThat(StudentEmailOtpChallenge.class.getAnnotation(jakarta.persistence.Table.class).name())
                .isEqualTo("student_email_otp_challenges");
        assertThat(CompanyVerificationDocument.class.getAnnotation(jakarta.persistence.Table.class).name())
                .isEqualTo("company_verification_documents");
    }

    @Test
    void sensitivePasswordHashIsIgnoredByJackson() throws Exception {
        Method getter = User.class.getMethod("getPasswordHash");
        assertThat(getter.isAnnotationPresent(JsonIgnore.class)).isTrue();
    }

    @Test
    void allRepositoryDerivedQueriesReferToRealEntityProperties() {
        validate(UserRepository.class, User.class);
        validate(StudentProfileRepository.class, StudentProfile.class);
        validate(CompanyRepository.class, Company.class);
        validate(RecruiterProfileRepository.class, RecruiterProfile.class);
        validate(JobRepository.class, Job.class);
        validate(JobSkillRepository.class, JobSkill.class);
        validate(ApplicationRepository.class, Application.class);
        validate(InterviewRepository.class, Interview.class);
        validate(NotificationRepository.class, Notification.class);
        validate(StudentVerificationRequestRepository.class, StudentVerificationRequest.class);
        validate(StudentVerificationDocumentRepository.class, StudentVerificationDocument.class);
        validate(StudentEmailOtpChallengeRepository.class, StudentEmailOtpChallenge.class);
        validate(CompanyVerificationDocumentRepository.class, CompanyVerificationDocument.class);
    }

    @Test
    void verificationEnumsMatchTheDatabaseValues() {
        assertThat(StudentVerificationStatus.values()).containsExactly(
                StudentVerificationStatus.PENDING, StudentVerificationStatus.VERIFIED,
                StudentVerificationStatus.REJECTED, StudentVerificationStatus.NEEDS_RESUBMISSION);
        assertThat(VerificationDocumentType.values()).containsExactly(
                VerificationDocumentType.COLLEGE_ID, VerificationDocumentType.DEGREE_CERTIFICATE,
                VerificationDocumentType.PROVISIONAL_CERTIFICATE, VerificationDocumentType.FINAL_MARKSHEET);
        assertThat(ProfileCategory.values()).containsExactly(
                ProfileCategory.CURRENT_STUDENT, ProfileCategory.GRADUATE_JOB_SEEKER);
    }

    @Test
    void currentStudentSubmissionRequiresCollegeIdAndUpdatesProfileCategory() {
        User studentUser = new User("Student", "student@example.edu", "encoded", UserRole.STUDENT);
        StudentProfile student = new StudentProfile(studentUser);
        var collegeId = document(VerificationDocumentType.COLLEGE_ID, "id-key");
        var request = new StudentVerificationRequest(student, ProfileCategory.CURRENT_STUDENT,
                "Example University", "student@example.edu", "REG-100", "Computer Science", 2027,
                java.time.LocalDateTime.now(), List.of(collegeId));
        assertThat(request.getDocuments()).containsExactly(collegeId);
        assertThat(collegeId.getVerificationRequest()).isSameAs(request);
        assertThat(student.getProfileCategory()).isEqualTo(ProfileCategory.CURRENT_STUDENT);
        assertThat(student.getProfileCategoryChangedAt()).isNotNull();
        student.changeProfileCategory(ProfileCategory.GRADUATE_JOB_SEEKER);
        assertThat(request.getProfileCategory()).isEqualTo(ProfileCategory.CURRENT_STUDENT);
        assertThat(request.getProfileCategory()).isNotEqualTo(student.getProfileCategory());
    }

    @Test
    void graduateSubmissionAllowsDegreeAndFinalMarksheetWithoutCollegeId() {
        User studentUser = new User("Graduate", "graduate@example.edu", "encoded", UserRole.STUDENT);
        StudentProfile student = new StudentProfile(studentUser);
        var degree = document(VerificationDocumentType.DEGREE_CERTIFICATE, "degree-key");
        var marksheet = document(VerificationDocumentType.FINAL_MARKSHEET, "marksheet-key");
        var request = new StudentVerificationRequest(student, ProfileCategory.GRADUATE_JOB_SEEKER,
                "Example University", "graduate@example.edu", "REG-101", "Computer Science", 2024,
                java.time.LocalDateTime.now(), List.of(degree, marksheet));
        assertThat(request.getDocuments()).extracting(StudentVerificationDocument::getDocumentType)
                .containsExactly(VerificationDocumentType.DEGREE_CERTIFICATE, VerificationDocumentType.FINAL_MARKSHEET);
        assertThat(student.getProfileCategory()).isEqualTo(ProfileCategory.GRADUATE_JOB_SEEKER);
    }

    @Test
    void profileCategoryDocumentRulesRejectMissingOrMismatchedDocuments() {
        User studentUser = new User("Student", "student@example.edu", "encoded", UserRole.STUDENT);
        StudentProfile student = new StudentProfile(studentUser);
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> new StudentVerificationRequest(student,
                ProfileCategory.CURRENT_STUDENT, "Example University", "student@example.edu", "REG-100",
                "Computer Science", 2027, java.time.LocalDateTime.now(), List.of())))
                .isInstanceOf(IllegalArgumentException.class);
        var collegeId = document(VerificationDocumentType.COLLEGE_ID, "id-key-3");
        var degree = document(VerificationDocumentType.DEGREE_CERTIFICATE, "degree-key-3");
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> new StudentVerificationRequest(student,
                ProfileCategory.CURRENT_STUDENT, "Example University", "student@example.edu", "REG-100",
                "Computer Science", 2027, java.time.LocalDateTime.now(), List.of(collegeId, degree))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> new StudentVerificationRequest(student,
                ProfileCategory.GRADUATE_JOB_SEEKER, "Example University", "student@example.edu", "REG-100",
                "Computer Science", 2024, java.time.LocalDateTime.now(), List.of(collegeId))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> new StudentVerificationRequest(student,
                ProfileCategory.GRADUATE_JOB_SEEKER, "Example University", "student@example.edu", "REG-100",
                "Computer Science", 2024, java.time.LocalDateTime.now(), List.of(degree,
                        document(VerificationDocumentType.DEGREE_CERTIFICATE, "degree-key-4")))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void otpChallengeUsesTheRegisteredPersonalEmailAndOnePendingIndexIsDeclared() {
        User studentUser = new User("Student", "student@example.edu", "encoded", UserRole.STUDENT);
        StudentProfile student = new StudentProfile(studentUser);
        var challenge = new StudentEmailOtpChallenge(student,
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                java.time.LocalDateTime.now().plusMinutes(5));
        assertThat(challenge.getRegisteredEmail()).isEqualTo("student@example.edu");

        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> new StudentVerificationRequest(student,
                ProfileCategory.CURRENT_STUDENT, "Example University", "other@example.edu", "REG-500",
                "Computing", 2027, java.time.LocalDateTime.now(),
                List.of(document(VerificationDocumentType.COLLEGE_ID, "id-key-5")))))
                .isInstanceOf(IllegalArgumentException.class);

        var table = StudentVerificationRequest.class.getAnnotation(jakarta.persistence.Table.class);
        assertThat(List.of(table.indexes())).anySatisfy(index -> {
            assertThat(index.name()).isEqualTo("uq_student_verification_one_pending");
            assertThat(index.unique()).isTrue();
            assertThat(index.columnList()).isEqualTo("pending_student_profile_id");
        });
        assertThat(StudentProfile.class.getDeclaredFields()).filteredOn(field -> field.getName().equals("profileCategory"))
                .singleElement().satisfies(field ->
                        assertThat(field.getAnnotation(jakarta.persistence.Column.class).nullable()).isTrue());
    }

    @Test
    void resubmissionCreatesANewRequestAndKeepsThePreviousRequestData() {
        User studentUser = new User("Student", "student@example.edu", "encoded", UserRole.STUDENT);
        StudentProfile student = new StudentProfile(studentUser);
        var first = new StudentVerificationRequest(student, ProfileCategory.CURRENT_STUDENT,
                "Example University", "student@example.edu", "REG-600", "Computing", 2027,
                java.time.LocalDateTime.now(), List.of(document(VerificationDocumentType.COLLEGE_ID, "id-key-6")));
        first.recordReview(new User("Admin", "admin@example.edu", "encoded", UserRole.ADMIN),
                StudentVerificationStatus.NEEDS_RESUBMISSION, java.time.LocalDateTime.now(), "Please provide a clearer image.");

        var second = new StudentVerificationRequest(student, ProfileCategory.CURRENT_STUDENT,
                "Example University", "student@example.edu", "REG-600", "Computing", 2027,
                java.time.LocalDateTime.now(), List.of(document(VerificationDocumentType.COLLEGE_ID, "id-key-7")));

        assertThat(second).isNotSameAs(first);
        assertThat(first.getStatus()).isEqualTo(StudentVerificationStatus.NEEDS_RESUBMISSION);
        assertThat(first.getReviewReason()).isEqualTo("Please provide a clearer image.");
        assertThat(first.getDocuments()).singleElement()
                .extracting(StudentVerificationDocument::getStorageKey).isEqualTo("id-key-6");
        assertThat(second.getStatus()).isEqualTo(StudentVerificationStatus.PENDING);
        assertThat(second.getDocuments()).singleElement()
                .extracting(StudentVerificationDocument::getStorageKey).isEqualTo("id-key-7");
    }

    private static StudentVerificationDocument document(VerificationDocumentType type, String storageKey) {
        return new StudentVerificationDocument(type, storageKey, "college-id.pdf", "application/pdf", 1024L,
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef");
    }

    private static void validate(Class<?> repository, Class<?> domainType) {
        List<Method> queryMethods = List.of(repository.getDeclaredMethods());
        assertThat(queryMethods).isNotEmpty();
        for (Method method : queryMethods) {
            if (method.isAnnotationPresent(org.springframework.data.jpa.repository.Query.class)) continue;
            // Redeclared Spring Data paging methods configure fetch graphs; they are not derived queries.
            if (method.getName().equals("findAll") && method.getParameterCount() == 1
                    && method.getParameterTypes()[0] == Pageable.class) {
                continue;
            }
            new PartTree(method.getName(), domainType);
        }
    }
}
