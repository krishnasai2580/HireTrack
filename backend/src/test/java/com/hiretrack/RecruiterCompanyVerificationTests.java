package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hiretrack.dto.request.CompanyLegalDetailsRequest;
import com.hiretrack.dto.response.CompanyVerificationDocumentResponse;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.CompanyDocumentType;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.repository.CompanyRepository;
import com.hiretrack.repository.CompanyVerificationDocumentRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.service.CompanyVerificationService;
import com.hiretrack.service.PrivateCompanyDocumentStorage;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;

class RecruiterCompanyVerificationTests {
    @TempDir Path temp;

    @Test
    void linkedRecruiterCanUpdateOnlyTheirPendingCompanyAndCannotChangeDecision() throws Exception {
        Fixture fixture = new Fixture();
        var response = fixture.service.updateMyCompanyLegalDetails(21L, legalDetails());

        assertThat(response.id()).isEqualTo(101L);
        assertThat(fixture.own.getLegalName()).isEqualTo("Own Example Ltd");
        assertThat(fixture.own.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(fixture.own.getReviewer()).isNull();
        assertThat(fixture.own.getReviewedAt()).isNull();
        assertThat(fixture.own.getReviewReason()).isNull();
        assertThat(fixture.other.getLegalName()).isNull();
        assertThatThrownBy(() -> fixture.service.review(101L, 21L,
                new com.hiretrack.dto.request.CompanyVerificationRequest(VerificationStatus.VERIFIED, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void recruiterCanUploadAndListPrivateDocumentsForTheirCompanyOnly() {
        Fixture fixture = new Fixture();
        byte[] pdf = "%PDF-1.7\ncompany proof".getBytes(StandardCharsets.US_ASCII);
        var uploaded = fixture.service.uploadMyCompanyDocument(21L, CompanyDocumentType.GST_CERTIFICATE,
                new MockMultipartFile("file", "gst-proof.pdf", "application/pdf", pdf));

        assertThat(uploaded.companyId()).isEqualTo(101L);
        assertThat(CompanyVerificationDocumentResponse.class.getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName).doesNotContain("storageKey", "url");
        assertThat(fixture.service.myCompanyDocuments(21L)).extracting("id").contains(uploaded.id());
        assertThat(fixture.own.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
    }

    @Test
    void recruiterCannotAccessAnotherCompanyOrNonPendingCompany() throws Exception {
        Fixture fixture = new Fixture();
        assertThatThrownBy(() -> fixture.service.updateMyCompanyLegalDetails(22L, legalDetails()))
                .isInstanceOf(AccessDeniedException.class);
        fixture.own.changeVerificationStatus(VerificationStatus.VERIFIED);
        assertThatThrownBy(() -> fixture.service.uploadMyCompanyDocument(21L, CompanyDocumentType.OTHER,
                new MockMultipartFile("file", "proof.pdf", "application/pdf",
                        "%PDF-1.7\nprivate".getBytes(StandardCharsets.US_ASCII))))
                .isInstanceOf(ConflictException.class);
    }

    private static CompanyLegalDetailsRequest legalDetails() {
        return new CompanyLegalDetailsRequest("Own Example Ltd", com.hiretrack.entity.CompanyLegalForm.OTHER,
                null, null, "legal@own.example", "Registered office", LocalDate.of(2020, 1, 1));
    }

    private final class Fixture {
        private final Company own = new Company("Own company");
        private final Company other = new Company("Other company");
        private final User recruiter = user(21L, UserRole.RECRUITER);
        private final User otherRecruiter = user(22L, UserRole.STUDENT);
        private final List<com.hiretrack.entity.CompanyVerificationDocument> savedDocuments = new java.util.ArrayList<>();
        private final CompanyVerificationDocumentRepository docs = proxy(CompanyVerificationDocumentRepository.class,
                Map.of("save", args -> {
                    var document = (com.hiretrack.entity.CompanyVerificationDocument) args[0];
                    savedDocuments.add(document);
                    return document;
                },
                        "findAllByCompany_IdOrderByUploadedAtDescIdDesc", args -> savedDocuments.stream()
                                .filter(doc -> doc.getCompany().getId().equals(args[0])).toList()));
        private final CompanyRepository companies = proxy(CompanyRepository.class, Map.of(
                "save", args -> args[0], "lockById", args -> Long.valueOf(101L).equals(args[0])
                        ? Optional.of(own) : Long.valueOf(202L).equals(args[0]) ? Optional.of(other) : Optional.empty(),
                "findById", args -> Long.valueOf(101L).equals(args[0])
                        ? Optional.of(own) : Long.valueOf(202L).equals(args[0]) ? Optional.of(other) : Optional.empty()));
        private final UserRepository users = proxy(UserRepository.class, Map.of("findById", args -> {
            if (Long.valueOf(21L).equals(args[0])) return Optional.of(recruiter);
            if (Long.valueOf(22L).equals(args[0])) return Optional.of(otherRecruiter);
            return Optional.empty();
        }));
        private final RecruiterProfileRepository profiles = proxy(RecruiterProfileRepository.class,
                Map.of("findByUser_Id", args -> Long.valueOf(21L).equals(args[0])
                        ? Optional.of(new RecruiterProfile(recruiter, own, "HR"))
                        : Long.valueOf(22L).equals(args[0]) ? Optional.of(new RecruiterProfile(otherRecruiter, other, "HR"))
                                : Optional.empty()));
        private final CompanyVerificationService service;

        Fixture() {
            try {
                setId(own, 101L);
                setId(other, 202L);
            } catch (ReflectiveOperationException exception) { throw new IllegalStateException(exception); }
            service = new CompanyVerificationService(companies, docs, users, profiles,
                    new PrivateCompanyDocumentStorage(temp.toString()));
        }
    }

    private static User user(long id, UserRole role) {
        User user = new User("Test recruiter", "recruiter" + id + "@example.test", "encoded", role);
        try { setId(user, id); } catch (ReflectiveOperationException exception) { throw new IllegalStateException(exception); }
        return user;
    }

    private static void setId(Object object, Long id) throws ReflectiveOperationException {
        Field field = object.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(object, id);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Map<String, Function<Object[], Object>> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "verification-test-proxy";
                default -> null;
            };
            Function<Object[], Object> answer = answers.get(method.getName());
            if (answer != null) return answer.apply(args);
            if (method.getReturnType() == boolean.class) return false;
            return null;
        });
    }
}
