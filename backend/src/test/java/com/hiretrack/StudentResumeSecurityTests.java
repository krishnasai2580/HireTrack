package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hiretrack.entity.*;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.repository.*;
import com.hiretrack.service.PrivateResumeStorage;
import com.hiretrack.service.StudentResumeService;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class StudentResumeSecurityTests {
    @TempDir Path temp;

    @Test
    void acceptsOnlyPdfExtensionMimeSignatureAndStructureAndStoresOpaqueKeyPrivately() {
        PrivateResumeStorage storage = new PrivateResumeStorage(temp.resolve("private").toString());
        var stored = storage.store(upload("candidate.pdf", "application/pdf", validPdf()));
        assertThat(storage.read(stored.storageKey())).containsExactly(validPdf());
        assertThat(stored.storageKey()).doesNotContain("candidate", "/", "\\");
        assertThat(Path.of(temp.resolve("private").toString(), stored.storageKey())).exists();
        assertThatThrownBy(() -> storage.store(upload("spoof.pdf", "application/pdf", "not a PDF".getBytes())))
                .isInstanceOf(InvalidOperationException.class);
        assertThatThrownBy(() -> storage.store(upload("wrong.txt", "application/pdf", validPdf())))
                .isInstanceOf(InvalidOperationException.class);
        assertThatThrownBy(() -> storage.store(upload("wrong.pdf", "text/plain", validPdf())))
                .isInstanceOf(InvalidOperationException.class);
    }

    @Test
    void rejectsFilesLargerThanFiveMbAndReportsStorageFailures() throws Exception {
        PrivateResumeStorage storage = new PrivateResumeStorage(temp.resolve("private").toString());
        assertThatThrownBy(() -> storage.store(upload("large.pdf", "application/pdf",
                new byte[(int) PrivateResumeStorage.MAX_FILE_SIZE + 1])))
                .isInstanceOf(InvalidOperationException.class);
        Path blocker = temp.resolve("not-a-directory"); Files.writeString(blocker, "x");
        PrivateResumeStorage unavailable = new PrivateResumeStorage(blocker.resolve("resumes").toString());
        assertThatThrownBy(() -> unavailable.store(upload("valid.pdf", "application/pdf", validPdf())))
                .isInstanceOf(PrivateResumeStorage.ResumeStorageException.class);
    }

    @Test
    void recruiterCanDownloadOnlyApplicantResumeForTheirVerifiedCompany() throws Exception {
        Fixture f = new Fixture();
        PrivateResumeStorage storage = new PrivateResumeStorage(temp.resolve("private").toString());
        var stored = storage.store(upload("resume.pdf", "application/pdf", validPdf()));
        f.student.replaceResume(stored.storageKey(), stored.filename(), stored.contentType(), stored.fileSize(), stored.checksum());
        StudentResumeService service = f.service(storage);
        assertThat(service.resumeForRecruiter(f.recruiter.getId(), f.application.getId()).bytes()).containsExactly(validPdf());
        assertThatThrownBy(() -> service.resumeForRecruiter(f.otherRecruiter.getId(), f.application.getId()))
                .isInstanceOf(AccessDeniedException.class);
        f.company.changeVerificationStatus(VerificationStatus.PENDING);
        assertThatThrownBy(() -> service.resumeForRecruiter(f.recruiter.getId(), f.application.getId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void failedReplacementValidationPreservesExistingResumeMetadataAndFile() {
        PrivateResumeStorage storage = new PrivateResumeStorage(temp.resolve("private").toString());
        var existing = storage.store(upload("old.pdf", "application/pdf", validPdf()));
        assertThatThrownBy(() -> storage.store(upload("new.pdf", "application/pdf", "invalid".getBytes())))
                .isInstanceOf(InvalidOperationException.class);
        assertThat(storage.read(existing.storageKey())).containsExactly(validPdf());
    }

    @Test
    void successfulReplacementKeepsOldFileUntilDatabaseCommitThenRemovesIt() throws Exception {
        PrivateResumeStorage storage = new PrivateResumeStorage(temp.resolve("private").toString());
        var old = storage.store(upload("old.pdf", "application/pdf", validPdf()));
        StudentProfile profile = new StudentProfile(new User("Student", "s@example.test", "hash", UserRole.STUDENT));
        profile.replaceResume(old.storageKey(), old.filename(), old.contentType(), old.fileSize(), old.checksum());
        StudentProfileRepository profiles = proxy(StudentProfileRepository.class, Map.of("lockByUserId", a -> Optional.of(profile),
                "saveAndFlush", a -> a[0]));
        StudentResumeService service = new StudentResumeService(profiles, proxy(ApplicationRepository.class, Map.of()),
                proxy(RecruiterProfileRepository.class, Map.of()), proxy(UserRepository.class, Map.of()), storage);
        TransactionSynchronizationManager.initSynchronization();
        try {
            var response = service.replaceForStudent(42L, upload("new.pdf", "application/pdf", validPdf()));
            assertThat(response.filename()).isEqualTo("new.pdf");
            assertThat(storage.read(old.storageKey())).containsExactly(validPdf());
            var callbacks = TransactionSynchronizationManager.getSynchronizations();
            callbacks.forEach(TransactionSynchronization::afterCommit);
            callbacks.forEach(callback -> callback.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
            assertThatThrownBy(() -> storage.read(old.storageKey())).isInstanceOf(PrivateResumeStorage.ResumeStorageException.class);
            assertThat(storage.read(profile.getResumeStorageKey())).containsExactly(validPdf());
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
    }

    @Test
    void databaseFailureDuringReplacementRemovesNewFileAndLeavesOldResume() throws Exception {
        PrivateResumeStorage storage = new PrivateResumeStorage(temp.resolve("private").toString());
        var old = storage.store(upload("old.pdf", "application/pdf", validPdf()));
        StudentProfile profile = new StudentProfile(new User("Student", "s@example.test", "hash", UserRole.STUDENT));
        profile.replaceResume(old.storageKey(), old.filename(), old.contentType(), old.fileSize(), old.checksum());
        StudentProfileRepository profiles = proxy(StudentProfileRepository.class, Map.of("lockByUserId", a -> Optional.of(profile),
                "saveAndFlush", a -> { throw new IllegalStateException("simulated persistence failure"); }));
        StudentResumeService service = new StudentResumeService(profiles, proxy(ApplicationRepository.class, Map.of()),
                proxy(RecruiterProfileRepository.class, Map.of()), proxy(UserRepository.class, Map.of()), storage);
        assertThatThrownBy(() -> service.replaceForStudent(42L, upload("new.pdf", "application/pdf", validPdf())))
                .isInstanceOf(IllegalStateException.class);
        assertThat(profile.getResumeStorageKey()).isEqualTo(old.storageKey());
        assertThat(storage.read(old.storageKey())).containsExactly(validPdf());
        assertThat(Files.list(temp.resolve("private")).count()).isEqualTo(1);
    }

    @Test
    void studentResumeResponseDoesNotHaveStorageKeyOrPathFields() {
        assertThat(com.hiretrack.dto.response.StudentResumeResponse.class.getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .containsExactly("filename", "contentType", "fileSize")
                .doesNotContain("storageKey", "path", "url");
    }

    private static MockMultipartFile upload(String filename, String type, byte[] bytes) {
        return new MockMultipartFile("file", filename, type, bytes);
    }
    private static byte[] validPdf() {
        return "%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }
    private static void setId(Object instance, long id) throws Exception {
        Field field = instance.getClass().getDeclaredField("id"); field.setAccessible(true); field.set(instance, id);
    }

    private class Fixture {
        final User studentUser = new User("Student", "student@example.test", "hash", UserRole.STUDENT);
        final StudentProfile student = new StudentProfile(studentUser);
        final Company company = new Company("Verified Co");
        final Company otherCompany = new Company("Other Co");
        final User recruiter = new User("Recruiter", "recruiter@example.test", "hash", UserRole.RECRUITER);
        final User otherRecruiter = new User("Other", "other@example.test", "hash", UserRole.RECRUITER);
        final RecruiterProfile ownProfile = new RecruiterProfile(recruiter, company, "HR");
        final RecruiterProfile otherProfile = new RecruiterProfile(otherRecruiter, otherCompany, "HR");
        final Job job = new Job(company, "Engineer", "Role", EmploymentType.FULL_TIME);
        final Application application = new Application(student, job, null);
        Fixture() throws Exception {
            setId(studentUser, 2); setId(student, 3); setId(company, 4); setId(otherCompany, 5);
            setId(recruiter, 6); setId(otherRecruiter, 7); setId(job, 8); setId(application, 9);
            company.changeVerificationStatus(VerificationStatus.VERIFIED);
            otherCompany.changeVerificationStatus(VerificationStatus.VERIFIED);
        }
        StudentResumeService service(PrivateResumeStorage storage) {
            StudentProfileRepository profiles = proxy(StudentProfileRepository.class, Map.of());
            ApplicationRepository apps = proxy(ApplicationRepository.class, Map.of("findById", a -> Optional.of(application)));
            RecruiterProfileRepository recruiters = proxy(RecruiterProfileRepository.class, Map.of("findByUser_Id", a ->
                    Long.valueOf(6).equals(a[0]) ? Optional.of(ownProfile) : Optional.of(otherProfile)));
            UserRepository users = proxy(UserRepository.class, Map.of());
            return new StudentResumeService(profiles, apps, recruiters, users, storage);
        }
    }

    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, Map<String, java.util.function.Function<Object[], Object>> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> {
            if (m.getDeclaringClass() == Object.class) return switch (m.getName()) { case "hashCode" -> System.identityHashCode(p); case "equals" -> p == a[0]; default -> "test-proxy"; };
            var answer = answers.get(m.getName()); if (answer != null) return answer.apply(a);
            if (m.getReturnType() == boolean.class) return false; return null;
        });
    }
}
