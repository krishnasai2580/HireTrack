package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hiretrack.entity.Company;
import com.hiretrack.entity.CompanyDocumentType;
import com.hiretrack.entity.CompanyLegalForm;
import com.hiretrack.entity.CompanyVerificationDocument;
import com.hiretrack.entity.ProfileCategory;
import com.hiretrack.entity.StudentEmailOtpChallenge;
import com.hiretrack.entity.StudentProfile;
import com.hiretrack.entity.StudentVerificationDocument;
import com.hiretrack.entity.StudentVerificationRequest;
import com.hiretrack.entity.StudentVerificationStatus;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationDocumentType;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class EntityIntegrityValidationTests {
    private static jakarta.validation.ValidatorFactory factory;
    private static Validator validator;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 17, 10, 0);
    private static final String HASH = "a".repeat(64);

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() { factory.close(); }

    @Test
    void resumeMetadataMayBeAbsentOrCompleteAndValid() {
        StudentProfile absent = studentProfile();
        assertThat(validator.validate(absent)).isEmpty();

        StudentProfile complete = studentProfile();
        complete.replaceResume("00000000-0000-0000-0000-000000000001", "resume.pdf", "application/pdf",
                StudentProfile.MAX_RESUME_FILE_SIZE, HASH);
        assertThat(validator.validate(complete)).isEmpty();
    }

    @Test
    void resumeMetadataRejectsPartialNonPdfAndOversizedCombinations() throws Exception {
        StudentProfile partial = studentProfile();
        setField(partial, "resumeStorageKey", "opaque-key");
        assertThat(validator.validate(partial)).anySatisfy(v ->
                assertThat(v.getPropertyPath().toString()).isEqualTo("resumeMetadataConsistent"));

        StudentProfile nonPdf = studentProfile();
        assertThatThrownBy(() -> nonPdf.replaceResume("opaque-key", "resume.txt", "text/plain", 10L, HASH))
                .isInstanceOf(IllegalArgumentException.class);

        StudentProfile tooLarge = studentProfile();
        assertThatThrownBy(() -> tooLarge.replaceResume("opaque-key", "resume.pdf", "application/pdf",
                StudentProfile.MAX_RESUME_FILE_SIZE + 1, HASH)).isInstanceOf(IllegalArgumentException.class);
        assertThat(tooLarge.getResumeStorageKey()).isNull();
    }

    @Test
    void otpEnforcesNonnegativeAttemptsExpiryAndConsumedVerification() throws Exception {
        StudentEmailOtpChallenge challenge = new StudentEmailOtpChallenge(studentProfile(), HASH,
                NOW, NOW.plusMinutes(5));
        assertThat(validator.validate(challenge)).isEmpty();
        challenge.recordFailedAttempt(NOW.plusSeconds(1));
        assertThat(challenge.getAttemptCount()).isEqualTo(1);
        challenge.markVerified(NOW.plusSeconds(2));
        assertThat(validator.validate(challenge)).isEmpty();

        StudentEmailOtpChallenge negativeCount = new StudentEmailOtpChallenge(studentProfile(), HASH,
                NOW, NOW.plusMinutes(5));
        setField(negativeCount, "attemptCount", -1);
        assertThat(validator.validate(negativeCount)).anySatisfy(v ->
                assertThat(v.getPropertyPath().toString()).isEqualTo("attemptCount"));

        StudentEmailOtpChallenge invalidExpiry = new StudentEmailOtpChallenge(studentProfile(), HASH,
                NOW, NOW.plusMinutes(5));
        setField(invalidExpiry, "expiresAt", NOW);
        assertThat(validator.validate(invalidExpiry)).anySatisfy(v ->
                assertThat(v.getPropertyPath().toString()).isEqualTo("stateConsistent"));
        assertThatThrownBy(() -> new StudentEmailOtpChallenge(studentProfile(), HASH, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);

        StudentEmailOtpChallenge verifiedButNotConsumed = new StudentEmailOtpChallenge(studentProfile(), HASH,
                NOW, NOW.plusMinutes(5));
        verifiedButNotConsumed.markVerified(NOW.plusSeconds(1));
        setField(verifiedButNotConsumed, "consumedAt", null);
        assertThat(validator.validate(verifiedButNotConsumed)).anySatisfy(v ->
                assertThat(v.getPropertyPath().toString()).isEqualTo("stateConsistent"));
    }

    @Test
    void companyDocumentRequiresLowercaseSha256AndEnforcesSizeAtDomainBoundary() throws Exception {
        Company company = new Company("Test company");
        User uploader = new User("Admin", "admin@example.test", "encoded", UserRole.ADMIN);
        CompanyVerificationDocument valid = new CompanyVerificationDocument(company,
                CompanyDocumentType.OTHER, "opaque-key", "proof.pdf", "application/pdf", 1,
                "b".repeat(64), uploader);
        assertThat(validator.validate(valid)).isEmpty();

        CompanyVerificationDocument invalidChecksum = new CompanyVerificationDocument(company,
                CompanyDocumentType.OTHER, "opaque-key", "proof.pdf", "application/pdf", 1,
                "b".repeat(64), uploader);
        setField(invalidChecksum, "checksum", "G".repeat(64));
        assertThat(validator.validate(invalidChecksum)).anySatisfy(v ->
                assertThat(v.getPropertyPath().toString()).isEqualTo("checksum"));

        assertThatThrownBy(() -> new CompanyVerificationDocument(company, CompanyDocumentType.OTHER,
                "opaque-key", "proof.pdf", "application/pdf", 0, "b".repeat(64), uploader))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CompanyVerificationDocument(company, CompanyDocumentType.OTHER,
                "opaque-key", "proof.pdf", "application/pdf", CompanyVerificationDocument.MAX_FILE_SIZE + 1,
                "b".repeat(64), uploader)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CompanyVerificationDocument(company, CompanyDocumentType.OTHER,
                "opaque-key", "proof.pdf", "application/pdf", 1, "B".repeat(64), uploader))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void studentVerificationReviewStateAllowsPendingAndValidDecisionsOnly() throws Exception {
        StudentVerificationRequest pending = verificationRequest();
        assertThat(validator.validate(pending)).isEmpty();

        User admin = new User("Admin", "admin@example.test", "encoded", UserRole.ADMIN);
        pending.recordReview(admin, StudentVerificationStatus.VERIFIED, NOW.plusMinutes(1), null);
        assertThat(validator.validate(pending)).isEmpty();
        assertThatThrownBy(() -> pending.recordReview(admin, StudentVerificationStatus.REJECTED,
                NOW.plusMinutes(2), "second decision")).isInstanceOf(IllegalStateException.class);

        StudentVerificationRequest rejected = verificationRequest();
        assertThatThrownBy(() -> rejected.recordReview(admin, StudentVerificationStatus.REJECTED,
                NOW.plusMinutes(1), "  ")).isInstanceOf(IllegalArgumentException.class);
        rejected.recordReview(admin, StudentVerificationStatus.NEEDS_RESUBMISSION,
                NOW.plusMinutes(1), "Please resubmit a clearer document.");
        assertThat(validator.validate(rejected)).isEmpty();

        StudentVerificationRequest inconsistent = verificationRequest();
        setField(inconsistent, "status", StudentVerificationStatus.REJECTED);
        assertThat(validator.validate(inconsistent)).anySatisfy(v ->
                assertThat(v.getPropertyPath().toString()).isEqualTo("reviewStateConsistent"));
    }

    private static StudentVerificationRequest verificationRequest() {
        StudentProfile student = studentProfile();
        StudentVerificationDocument document = new StudentVerificationDocument(VerificationDocumentType.COLLEGE_ID,
                "opaque-key", "college-id.pdf", "application/pdf", 10L, HASH);
        return new StudentVerificationRequest(student, ProfileCategory.CURRENT_STUDENT,
                "Example University", student.getUser().getEmail(), "REG-123", "Computer Science", 2027,
                NOW, List.of(document));
    }

    private static StudentProfile studentProfile() {
        return new StudentProfile(new User("Student", "student@example.test", "encoded", UserRole.STUDENT));
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
