package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.CompanyDocumentType;
import com.hiretrack.entity.CompanyVerificationDocument;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.repository.CompanyRepository;
import com.hiretrack.repository.CompanyVerificationDocumentRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.service.CompanyVerificationService;
import com.hiretrack.service.PrivateCompanyDocumentStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;

class CompanyDocumentSecurityTests {
    @TempDir Path temp;

    @Test
    void validatesMimeTypeExtensionAndFileContentAndStoresPrivately() {
        PrivateCompanyDocumentStorage storage = new PrivateCompanyDocumentStorage(temp.toString());
        byte[] pdf = "%PDF-1.7\nminimal test".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var stored = storage.store(new MockMultipartFile("file", "evidence.pdf", "application/pdf", pdf));
        assertThat(storage.read(stored.storageKey())).containsExactly(pdf);
        assertThat(stored.checksum()).hasSize(64);
        assertThat(stored.storageKey()).doesNotContain("evidence").doesNotContain("/");

        assertThatThrownBy(() -> storage.store(new MockMultipartFile("file", "spoof.pdf", "application/pdf", "not a PDF".getBytes())))
                .isInstanceOf(InvalidOperationException.class);
        assertThatThrownBy(() -> storage.store(new MockMultipartFile("file", "evidence.png", "image/png", pdf)))
                .isInstanceOf(InvalidOperationException.class);
    }

    @Test
    void rejectsFilesOverTheConfiguredSizeLimit() {
        PrivateCompanyDocumentStorage storage = new PrivateCompanyDocumentStorage(temp.toString());
        byte[] tooLarge = new byte[(int) PrivateCompanyDocumentStorage.MAX_FILE_SIZE + 1];
        assertThatThrownBy(() -> storage.store(new MockMultipartFile("file", "large.pdf", "application/pdf", tooLarge)))
                .isInstanceOf(InvalidOperationException.class);
    }

    @Test
    void recruiterCanDownloadOnlyDocumentsForTheirOwnCompany() throws Exception {
        PrivateCompanyDocumentStorage storage = new PrivateCompanyDocumentStorage(temp.toString());
        byte[] bytes = "%PDF-1.7\nprivate".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var stored = storage.store(new MockMultipartFile("file", "proof.pdf", "application/pdf", bytes));
        Company ownCompany = new Company("Own Co"); setId(ownCompany, 1L);
        Company otherCompany = new Company("Other Co"); setId(otherCompany, 2L);
        User owner = user(10L, "owner@example.com");
        User otherRecruiter = user(11L, "other@example.com");
        CompanyVerificationDocument doc = new CompanyVerificationDocument(ownCompany,
                CompanyDocumentType.CERTIFICATE_OF_INCORPORATION, stored.storageKey(), stored.originalFilename(),
                stored.contentType(), stored.fileSize(), stored.checksum(), owner);
        setId(doc, 21L);
        var service = service(doc, owner, otherRecruiter, ownCompany, otherCompany, storage);

        assertThat(service.download(1L, 21L, 10L, "RECRUITER").bytes()).containsExactly(bytes);
        assertThatThrownBy(() -> service.download(1L, 21L, 11L, "RECRUITER"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void documentResponseDoesNotExposePrivateStorageKeysOrFilesystemPaths() {
        assertThat(com.hiretrack.dto.response.CompanyVerificationDocumentResponse.class.getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .doesNotContain("storageKey", "path", "url");
    }

    private static CompanyVerificationService service(CompanyVerificationDocument doc, User owner, User other,
            Company ownCompany, Company otherCompany, PrivateCompanyDocumentStorage storage) {
        CompanyVerificationDocumentRepository documents = proxy(CompanyVerificationDocumentRepository.class, Map.of(
                "findByIdAndCompany_Id", args -> Long.valueOf(21L).equals(args[0]) ? Optional.of(doc) : Optional.empty()));
        UserRepository users = proxy(UserRepository.class, Map.of("findById", args -> {
            if (Long.valueOf(10L).equals(args[0])) return Optional.of(owner);
            if (Long.valueOf(11L).equals(args[0])) return Optional.of(other);
            return Optional.empty();
        }));
        RecruiterProfileRepository recruiters = proxy(RecruiterProfileRepository.class, Map.of("findByUser_Id", args ->
                Long.valueOf(10L).equals(args[0]) ? Optional.of(new RecruiterProfile(owner, ownCompany, "HR"))
                        : Optional.of(new RecruiterProfile(other, otherCompany, "HR"))));
        CompanyRepository companies = proxy(CompanyRepository.class, Map.of());
        return new CompanyVerificationService(companies, documents, users, recruiters, storage);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Map<String, java.util.function.Function<Object[], Object>> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "test-proxy";
                default -> null;
            };
            var answer = answers.get(method.getName());
            if (answer != null) return answer.apply(args);
            if (method.getReturnType() == boolean.class) return false;
            return null;
        });
    }

    private static User user(long id, String email) throws Exception {
        User user = new User("Recruiter", email, "encoded", UserRole.RECRUITER);
        setId(user, id);
        return user;
    }

    private static void setId(Object instance, Long id) throws Exception {
        Field field = instance.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(instance, id);
    }
}
