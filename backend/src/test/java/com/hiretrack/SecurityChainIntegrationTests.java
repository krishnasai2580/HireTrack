package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import com.hiretrack.controller.HealthController;
import com.hiretrack.controller.AdminController;
import com.hiretrack.controller.AdminPasswordResetController;
import com.hiretrack.service.AdminPasswordResetService;
import com.hiretrack.controller.RecruiterController;
import com.hiretrack.controller.ApplicationController;
import com.hiretrack.controller.InterviewController;
import com.hiretrack.controller.StudentVerificationController;
import com.hiretrack.controller.StudentEducationalVerificationController;
import com.hiretrack.controller.AdminStudentVerificationController;
import com.hiretrack.controller.CompanyVerificationDocumentController;
import com.hiretrack.controller.RecruiterCompanyVerificationController;
import com.hiretrack.controller.StudentResumeController;
import com.hiretrack.controller.RecruiterResumeController;
import com.hiretrack.controller.AdminStudentResumeController;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.RecruiterProfile;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.entity.JobStatus;
import com.hiretrack.exception.GlobalExceptionHandler;
import com.hiretrack.repository.ApplicationRepository;
import com.hiretrack.repository.CompanyRepository;
import com.hiretrack.repository.InterviewRepository;
import com.hiretrack.repository.NotificationRepository;
import com.hiretrack.repository.JobRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.StudentProfileRepository;
import com.hiretrack.repository.UserRepository;
import com.hiretrack.service.CompanyService;
import com.hiretrack.service.AdminManagementService;
import com.hiretrack.service.RecruiterProfileService;
import com.hiretrack.service.RecruiterWorkspaceService;
import com.hiretrack.service.ApplicationService;
import com.hiretrack.service.InterviewService;
import com.hiretrack.service.NotificationService;
import com.hiretrack.service.StudentEmailOtpService;
import com.hiretrack.service.StudentEducationalVerificationService;
import com.hiretrack.service.CompanyVerificationService;
import com.hiretrack.service.PrivateCompanyDocumentStorage;
import com.hiretrack.service.PrivateResumeStorage;
import com.hiretrack.service.StudentResumeService;
import com.hiretrack.security.JwtSecurityConfiguration;
import com.hiretrack.security.SecurityConfig;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.HttpServletResponse;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.core.env.MapPropertySource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.security.access.prepost.PreAuthorize;

class SecurityChainIntegrationTests {
    private AnnotationConfigWebApplicationContext context;
    private JwtEncoder encoder;
    private JwtDecoder decoder;
    private TestAccountStore accounts;
    private TestCompanyStore companies;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("security-test", java.util.Map.of(
                "app.jwt.secret", "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU2Nzg=",
                "app.jwt.expiration-ms", "900000")));
        context.register(TestSecurityConfiguration.class);
        context.refresh();
        assertThat(context.getBeansOfType(org.springframework.security.web.SecurityFilterChain.class)).isNotEmpty();
        encoder = context.getBean(JwtEncoder.class);
        decoder = context.getBean(JwtDecoder.class);
        accounts = context.getBean(TestAccountStore.class);
        companies = context.getBean(TestCompanyStore.class);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        accounts.set(UserRole.STUDENT, AccountStatus.ACTIVE);
    }

    @AfterEach
    void tearDown() {
        if (context != null) context.close();
    }

    @Test
    void healthAndLoginArePublicButProtectedRoutesRequireBearerToken() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk());
        mvc.perform(post("/api/auth/login")).andExpect(status().isOk());
        mvc.perform(post("/api/auth/register")).andExpect(status().isOk());
        mvc.perform(get("/security-probe/student")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void genericRequestIsPublicButLegacyCompletionAndTemporaryPasswordChangeRequireAuthentication() throws Exception {
        // This isolated security context intentionally does not register PasswordResetController;
        // reaching MVC's fallback error proves authentication did not stop the anonymous request first.
        mvc.perform(post("/api/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"account@example.test\"}"))
                .andExpect(result -> org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isNotEqualTo(401));
        mvc.perform(post("/api/auth/password-reset/complete").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/password/change").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"A-new-long-password-123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentEmailOtpEndpointsRequireStudentRole() throws Exception {
        mvc.perform(post("/api/students/me/verification/email-otp"))
                .andExpect(status().isUnauthorized());
        String recruiterToken = token("RECRUITER", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        mvc.perform(post("/api/students/me/verification/email-otp")
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());
        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.STUDENT, AccountStatus.ACTIVE);
        mvc.perform(post("/api/students/me/verification/email-otp")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isNotFound()); // Role accepted; the isolated test profile repository has no profile.
    }

    @Test
    void educationalVerificationRoutesAreRestrictedToStudentAndAdminRoles() throws Exception {
        mvc.perform(get("/api/students/me/verification")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/student-verifications")).andExpect(status().isUnauthorized());

        String recruiterToken = token("RECRUITER", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        mvc.perform(get("/api/students/me/verification").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/student-verifications").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());

        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.STUDENT, AccountStatus.ACTIVE);
        mvc.perform(get("/api/students/me/verification").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/student-verifications").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);
        mvc.perform(get("/api/admin/student-verifications").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void passwordResetRequestManagementRequiresAdminRole() throws Exception {
        mvc.perform(get("/api/admin/password-reset-requests/pending"))
                .andExpect(status().isUnauthorized());
        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.STUDENT, AccountStatus.ACTIVE);
        mvc.perform(get("/api/admin/password-reset-requests/pending").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        String recruiterToken = token("RECRUITER", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        mvc.perform(get("/api/admin/password-reset-requests/history").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());
        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);
        mvc.perform(get("/api/admin/password-reset-requests/pending").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void temporaryPasswordAdministrationIsAdminOnly() throws Exception {
        String path = "/api/admin/password-reset-requests/temporary-password/generate";
        mvc.perform(post(path)).andExpect(status().isUnauthorized());
        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.STUDENT, AccountStatus.ACTIVE);
        mvc.perform(post(path).header("Authorization", "Bearer " + studentToken)).andExpect(status().isForbidden());
        String recruiterToken = token("RECRUITER", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        mvc.perform(post(path).header("Authorization", "Bearer " + recruiterToken)).andExpect(status().isForbidden());
        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);
        mvc.perform(post(path).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.temporaryPassword").value("A".repeat(43)));
    }

    @Test
    void temporaryPasswordTokenCanOnlyReachPasswordChangeAndIsInvalidatedAfterward() throws Exception {
        accounts.forceTemporaryPassword();
        String temporaryToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder, 1L, true);
        mvc.perform(get("/security-probe/student").header("Authorization", "Bearer " + temporaryToken))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/password/change").header("Authorization", "Bearer " + temporaryToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"A-new-long-password-123\"}"))
                .andExpect(result -> org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isNotEqualTo(401));
        accounts.finishTemporaryPasswordChange();
        mvc.perform(post("/api/auth/password/change").header("Authorization", "Bearer " + temporaryToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"A-new-long-password-123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void companyDocumentsArePrivateAndAdminListsRequireAdminRole() throws Exception {
        mvc.perform(get("/api/companies/8/verification-documents/1"))
                .andExpect(status().isUnauthorized());
        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        mvc.perform(get("/api/companies/8/verification-documents/1")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/companies/8/documents")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);
        mvc.perform(get("/api/admin/companies/8/documents")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void recruiterCompanySubmissionRoutesRequireRecruiterRole() throws Exception {
        mvc.perform(get("/api/recruiters/me/company/verification")).andExpect(status().isUnauthorized());
        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        mvc.perform(get("/api/recruiters/me/company/verification")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);
        mvc.perform(get("/api/recruiters/me/company/verification")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void verifiedBearerTokenAuthenticatesAndRoleChecksReturnForbidden() throws Exception {
        String token = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        mvc.perform(get("/security-probe/student").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mvc.perform(get("/security-probe/recruiter").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        String recruiterToken = token("RECRUITER", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        mvc.perform(get("/security-probe/student").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/security-probe/admin").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());
        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);
        mvc.perform(get("/security-probe/admin").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void adminCanVerifyPendingCompanyAndInvalidTargetIsRejected() throws Exception {
        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);

        mvc.perform(patch("/api/admin/companies/8/verification")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\",\"reason\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(8))
                .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));

        mvc.perform(patch("/api/admin/companies/8/verification")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isConflict());

        mvc.perform(patch("/api/admin/companies/8/verification")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PENDING\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(patch("/api/admin/companies/8/verification")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void studentRecruiterAndUnauthenticatedUsersCannotVerifyCompanies() throws Exception {
        mvc.perform(patch("/api/admin/companies/8/verification")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isUnauthorized());

        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        mvc.perform(patch("/api/admin/companies/8/verification")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isForbidden());

        String recruiterToken = token("RECRUITER", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        mvc.perform(patch("/api/admin/companies/8/verification")
                        .header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanOnboardAnActiveStudentButOtherRolesCannot() throws Exception {
        companies.company.changeVerificationStatus(VerificationStatus.VERIFIED);
        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);
        mvc.perform(post("/api/admin/recruiters").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":43,\"companyId\":8,\"designation\":\"HR Manager\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(43))
                .andExpect(jsonPath("$.companyId").value(8))
                .andExpect(jsonPath("$.designation").value("HR Manager"));
        assertThat(accounts.candidate.getRole()).isEqualTo(UserRole.RECRUITER);

        accounts.set(UserRole.STUDENT, AccountStatus.ACTIVE);
        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        mvc.perform(post("/api/admin/recruiters").header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":43,\"companyId\":8}"))
                .andExpect(status().isForbidden());

        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        String recruiterToken = token("RECRUITER", 42L, Instant.now().plusSeconds(600), encoder);
        mvc.perform(post("/api/admin/recruiters").header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":43,\"companyId\":8}"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/admin/recruiters").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":43,\"companyId\":8}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminManagementReadEndpointsRequireAdminAndSupportPageParameters() throws Exception {
        java.util.List<String> paths = java.util.List.of("/api/admin/dashboard", "/api/admin/students?page=1&size=1&sort=email,asc",
                "/api/admin/recruiters", "/api/admin/companies", "/api/admin/jobs", "/api/admin/applications");
        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        String recruiterToken = token("RECRUITER", 42L, Instant.now().plusSeconds(600), encoder);
        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);

        for (String path : paths) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        accounts.set(UserRole.STUDENT, AccountStatus.ACTIVE);
        for (String path : paths) {
            mvc.perform(get(path).header("Authorization", "Bearer " + studentToken))
                    .andExpect(status().isForbidden());
        }
        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        for (String path : paths) {
            mvc.perform(get(path).header("Authorization", "Bearer " + recruiterToken))
                    .andExpect(status().isForbidden());
        }
        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);
        for (String path : paths) {
            mvc.perform(get(path).header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/admin/students?page=1&size=1&sort=email,asc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void recruiterWorkspaceEndpointsRequireRecruiterAndUseTheAuthenticatedAccount() throws Exception {
        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);
        String recruiterToken = token("RECRUITER", 42L, Instant.now().plusSeconds(600), encoder);
        java.util.List<String> paths = java.util.List.of("/api/recruiters/me/profile", "/api/recruiters/me/jobs",
                "/api/recruiters/me/dashboard");

        for (String path : paths) mvc.perform(get(path)).andExpect(status().isUnauthorized());
        accounts.set(UserRole.STUDENT, AccountStatus.ACTIVE);
        for (String path : paths) mvc.perform(get(path).header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);
        for (String path : paths) mvc.perform(get(path).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        mvc.perform(get("/api/recruiters/me/profile").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(42))
                .andExpect(jsonPath("$.company.id").value(8));
        mvc.perform(get("/api/recruiters/me/jobs?page=0&size=5").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/recruiters/me/dashboard").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalJobs").value(0))
                .andExpect(jsonPath("$.openJobs").value(0))
                .andExpect(jsonPath("$.totalApplications").value(0))
                .andExpect(jsonPath("$.upcomingInterviews").value(0));
    }

    @Test
    void applicationAndInterviewRoutesEnforceTheirStudentAndRecruiterRoles() throws Exception {
        java.util.List<String> studentRoutes = java.util.List.of("/api/applications/me", "/api/students/me/resume");
        java.util.List<String> recruiterRoutes = java.util.List.of("/api/applications/job/3", "/api/interviews/application/3", "/api/applications/3/resume");
        java.util.List<String> interviewWriteRoutes = java.util.List.of("/api/interviews");
        String studentToken = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        String recruiterToken = token("RECRUITER", 42L, Instant.now().plusSeconds(600), encoder);
        String adminToken = token("ADMIN", 42L, Instant.now().plusSeconds(600), encoder);

        for (String path : studentRoutes) mvc.perform(get(path)).andExpect(status().isUnauthorized());
        for (String path : recruiterRoutes) mvc.perform(get(path)).andExpect(status().isUnauthorized());
        for (String path : interviewWriteRoutes) mvc.perform(post(path)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/interviews/3/status")).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/applications/3/status")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/students/3/resume")).andExpect(status().isUnauthorized());

        accounts.set(UserRole.STUDENT, AccountStatus.ACTIVE);
        mvc.perform(get("/api/applications/job/3").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/interviews/application/3").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isNotFound());
        for (String path : interviewWriteRoutes) mvc.perform(post(path).header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationId\":3,\"interviewDate\":\"2099-01-01T12:00:00\",\"interviewMode\":\"ONLINE\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/interviews/3/status").header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"interviewStatus\":\"COMPLETED\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/applications/3/status").header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"applicationStatus\":\"REJECTED\"}"))
                .andExpect(status().isForbidden());

        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        for (String path : studentRoutes) mvc.perform(get(path).header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());
        for (String path : recruiterRoutes) {
            var result = mvc.perform(get(path).header("Authorization", "Bearer " + recruiterToken));
            if (path.endsWith("/resume")) result.andExpect(status().isForbidden()); // Company is not verified in this fixture.
            else result.andExpect(status().isNotFound());
        }
        for (String path : interviewWriteRoutes) mvc.perform(post(path).header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationId\":3,\"interviewDate\":\"2099-01-01T12:00:00\",\"interviewMode\":\"ONLINE\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/interviews/3/status").header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"interviewStatus\":\"COMPLETED\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/applications/3/status").header("Authorization", "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"applicationStatus\":\"UNDER_REVIEW\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/students/me/resume").header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());

        accounts.set(UserRole.ADMIN, AccountStatus.ACTIVE);
        mvc.perform(get("/api/admin/students/3/resume").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
        for (String path : studentRoutes) mvc.perform(get(path).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        for (String path : recruiterRoutes) mvc.perform(get(path).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/students/me/resume").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/applications/3/status").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"applicationStatus\":\"REJECTED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void malformedExpiredAndBadSignatureTokensAreRejected() throws Exception {
        mvc.perform(get("/security-probe/student").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
        // The JWT validator allows a small clock skew; make expiry unambiguously past it.
        String expired = token("STUDENT", 42L, Instant.now().minusSeconds(300), encoder);
        mvc.perform(get("/security-probe/student").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
        String valid = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        String[] parts = valid.split("\\.");
        char replacement = parts[2].charAt(0) == 'A' ? 'B' : 'A';
        String invalidSignature = parts[0] + "." + parts[1] + "." + replacement + parts[2].substring(1);
        mvc.perform(get("/security-probe/student").header("Authorization", "Bearer " + invalidSignature))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accountStatusAndCurrentRoleAreRecheckedForEachToken() throws Exception {
        String token = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        accounts.set(UserRole.STUDENT, AccountStatus.SUSPENDED);
        mvc.perform(get("/security-probe/student").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        accounts.set(UserRole.RECRUITER, AccountStatus.ACTIVE);
        mvc.perform(get("/security-probe/student").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        String unknownUserToken = token("STUDENT", 99L, Instant.now().plusSeconds(600), encoder);
        mvc.perform(get("/security-probe/student").header("Authorization", "Bearer " + unknownUserToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void decoderRejectsTokensWithMissingIdentityClaims() {
        Instant now = Instant.now();
        JwtClaimsSet incomplete = JwtClaimsSet.builder().issuer("hiretrack").subject("student@example.com")
                .issuedAt(now).expiresAt(now.plusSeconds(300)).build();
        String token = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), incomplete)).getTokenValue();
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void decoderValidatesSignatureAndTrustedIdentityClaims() {
        String signed = token("STUDENT", 42L, Instant.now().plusSeconds(600), encoder);
        Jwt jwt = decoder.decode(signed);
        assertThat(jwt.getClaimAsString("role")).isEqualTo("STUDENT");
        assertThat(jwt.getSubject()).isEqualTo("student@example.com");
        byte[] otherSecret = new byte[32];
        java.util.Arrays.fill(otherSecret, (byte) 7);
        SecretKey wrongKey = new SecretKeySpec(otherSecret, "HmacSHA256");
        JwtEncoder otherEncoder = new org.springframework.security.oauth2.jwt.NimbusJwtEncoder(new ImmutableSecret<>(wrongKey));
        String signedByOtherKey = token("STUDENT", 42L, Instant.now().plusSeconds(600), otherEncoder);
        assertThatThrownBy(() -> decoder.decode(signedByOtherKey)).isInstanceOf(JwtException.class);
    }

    private static String token(String role, long userId, Instant expiresAt, JwtEncoder jwtEncoder) {
        return token(role, userId, expiresAt, jwtEncoder, 0L, false);
    }

    private static String token(String role, long userId, Instant expiresAt, JwtEncoder jwtEncoder,
            long authVersion, boolean changeOnly) {
        Instant now = Instant.now();
        Instant issuedAt = expiresAt.isBefore(now) ? expiresAt.minusSeconds(60) : now;
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("hiretrack").subject("student@example.com")
                .issuedAt(issuedAt).expiresAt(expiresAt).claim("uid", userId)
                .claim("email", "student@example.com").claim("role", role)
                .claim("auth_version", authVersion).claim("password_change_only", changeOnly).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    static final class TestAccountStore {
        private User user;
        private final User candidate;
        TestAccountStore() {
            user = new User("Test Student", "student@example.com", "not-a-real-password-hash", UserRole.STUDENT);
            setId(user, 42L);
            candidate = new User("Onboarding Candidate", "candidate@example.com", "not-a-real-password-hash", UserRole.STUDENT);
            setId(candidate, 43L);
        }
        void set(UserRole role, AccountStatus status) {
            if (user.getRole() != role || user.getAccountStatus() != status) {
                user = new User("Test Student", "student@example.com", "not-a-real-password-hash", role);
                user.changeAccountStatus(status);
                setId(user, 42L);
            }
        }
        void forceTemporaryPassword() {
            user.issueTemporaryPassword("encoded-temporary-password", LocalDateTime.now().plusMinutes(15), 501L);
        }
        void finishTemporaryPasswordChange() { user.completeTemporaryPasswordChange("encoded-new-password"); }
        private static void setId(User user, Long id) {
            try {
                Field field = User.class.getDeclaredField("id");
                field.setAccessible(true);
                field.set(user, id);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @EnableSpringDataWebSupport
    @Import({SecurityConfig.class, JwtSecurityConfiguration.class, HealthController.class, ProbeController.class,
            AdminController.class, AdminPasswordResetController.class, RecruiterController.class, ApplicationController.class, InterviewController.class,
            CompanyVerificationDocumentController.class, RecruiterCompanyVerificationController.class,
            CompanyVerificationService.class, PrivateCompanyDocumentStorage.class,
            StudentVerificationController.class, StudentEducationalVerificationController.class,
            StudentResumeController.class, RecruiterResumeController.class, AdminStudentResumeController.class,
            StudentResumeService.class, PrivateResumeStorage.class,
            AdminStudentVerificationController.class, StudentEducationalVerificationService.class, StudentEmailOtpService.class,
            CompanyService.class, RecruiterProfileService.class, RecruiterWorkspaceService.class,
            ApplicationService.class, InterviewService.class, NotificationService.class, AdminManagementService.class, GlobalExceptionHandler.class})
    static class TestSecurityConfiguration {
        @Bean com.hiretrack.service.EmailSender emailSender() {
            return new com.hiretrack.service.EmailSender() {
                @Override public boolean isConfigured() { return true; }
                @Override public void send(String to, String subject, String text) { }
            };
        }
        @Bean AdminPasswordResetService adminPasswordResetService(
                com.hiretrack.repository.PasswordResetRequestRepository requests, UserRepository users,
                com.hiretrack.service.PasswordResetService passwordResets) {
            return new AdminPasswordResetService(requests, users, passwordResets);
        }
        @Bean com.hiretrack.service.PasswordResetService passwordResetService() {
            return new com.hiretrack.service.PasswordResetService(null, null, null, null,
                    (com.hiretrack.service.EmailSender) null, null, "", new java.security.SecureRandom(),
                    java.time.Clock.systemUTC()) {
                @Override public String generateTemporaryPassword() { return "A".repeat(43); }
            };
        }
        @Bean com.hiretrack.repository.PasswordResetRequestRepository passwordResetRequestRepository() {
            return (com.hiretrack.repository.PasswordResetRequestRepository) Proxy.newProxyInstance(
                    com.hiretrack.repository.PasswordResetRequestRepository.class.getClassLoader(),
                    new Class<?>[]{com.hiretrack.repository.PasswordResetRequestRepository.class},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> "TestPasswordResetRequestRepository";
                        };
                        if (method.getName().equals("findAllByStatus"))
                            return new PageImpl<>(java.util.List.of(), (Pageable) args[1], 0);
                        if (method.getName().equals("findAll"))
                            return new PageImpl<>(java.util.List.of(), (Pageable) args[0], 0);
                        return null;
                    });
        }
        @Bean JsonMapper jsonMapper() { return JsonMapper.builder().build(); }
        @Bean TestAccountStore testAccountStore() { return new TestAccountStore(); }
        @Bean TestCompanyStore testCompanyStore() { return new TestCompanyStore(); }
        @Bean UserRepository userRepository(TestAccountStore store) {
            return (UserRepository) Proxy.newProxyInstance(UserRepository.class.getClassLoader(),
                    new Class<?>[]{UserRepository.class}, (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) {
                            return switch (method.getName()) {
                                case "hashCode" -> System.identityHashCode(proxy);
                                case "equals" -> proxy == args[0];
                                case "toString" -> "TestUserRepository";
                                default -> null;
                            };
                        }
                        if (method.getName().equals("findById")) {
                            Long id = (Long) args[0];
                            if (id.equals(store.user.getId())) return Optional.of(store.user);
                            if (id.equals(store.candidate.getId())) return Optional.of(store.candidate);
                            return Optional.empty();
                        }
                        if (method.getName().equals("countByRole")) return 0L;
                        if (method.getName().equals("findAllByRole"))
                            return new PageImpl<>(java.util.List.of(), (Pageable) args[1], 0);
                        if (method.getName().equals("save")) return args[0];
                        if (method.getReturnType() == boolean.class) return false;
                        return null;
                    });
        }
        @Bean CompanyRepository companyRepository(TestCompanyStore store) {
            return (CompanyRepository) Proxy.newProxyInstance(CompanyRepository.class.getClassLoader(),
                    new Class<?>[]{CompanyRepository.class}, (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) {
                            return switch (method.getName()) {
                                case "hashCode" -> System.identityHashCode(proxy);
                                case "equals" -> proxy == args[0];
                                case "toString" -> "TestCompanyRepository";
                                default -> null;
                            };
                        }
                        if (method.getName().equals("findById") || method.getName().equals("lockById")) {
                            return Long.valueOf(8L).equals(args[0]) ? Optional.of(store.company) : Optional.empty();
                        }
                        if (method.getName().equals("count") || method.getName().startsWith("countBy")) return 0L;
                        if (method.getName().equals("countByVerificationStatus")) return 0L;
                        if (method.getName().equals("findAll"))
                            return new PageImpl<>(java.util.List.of(), (Pageable) args[0], 0);
                        if (method.getName().equals("save")) return args[0];
                        if (method.getReturnType() == boolean.class) return false;
                        return null;
                    });
        }
        @Bean com.hiretrack.repository.CompanyVerificationDocumentRepository companyVerificationDocumentRepository() {
            return (com.hiretrack.repository.CompanyVerificationDocumentRepository) Proxy.newProxyInstance(
                    com.hiretrack.repository.CompanyVerificationDocumentRepository.class.getClassLoader(),
                    new Class<?>[]{com.hiretrack.repository.CompanyVerificationDocumentRepository.class},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "TestCompanyVerificationDocumentRepository";
                            default -> null;
                        };
                        if (method.getName().equals("existsByCompany_Id")) return true;
                        if (method.getName().equals("findByIdAndCompany_Id")) return Optional.empty();
                        if (method.getName().equals("findAllByCompany_IdOrderByUploadedAtDescIdDesc")) return java.util.List.of();
                        return null;
                    });
        }
        @Bean RecruiterProfileRepository recruiterProfileRepository(TestAccountStore accounts, TestCompanyStore companies) {
            return (RecruiterProfileRepository) Proxy.newProxyInstance(RecruiterProfileRepository.class.getClassLoader(),
                    new Class<?>[]{RecruiterProfileRepository.class}, (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) {
                            return switch (method.getName()) {
                                case "hashCode" -> System.identityHashCode(proxy);
                                case "equals" -> proxy == args[0];
                                case "toString" -> "TestRecruiterProfileRepository";
                                default -> null;
                            };
                        }
                        if (method.getName().equals("findByUser_Id")) {
                            Long userId = (Long) args[0];
                            if (Long.valueOf(42L).equals(userId)
                                    && accounts.user.getRole() == UserRole.RECRUITER) {
                                return Optional.of(new RecruiterProfile(accounts.user, companies.company, "HR Manager"));
                            }
                            return Optional.empty();
                        }
                        if (method.getName().equals("findAll"))
                            return new PageImpl<>(java.util.List.of(), (Pageable) args[0], 0);
                        if (method.getName().equals("save")) return args[0];
                        if (method.getReturnType() == boolean.class) return false;
                        return null;
                    });
        }
        @Bean StudentProfileRepository studentProfileRepository() {
            return (StudentProfileRepository) Proxy.newProxyInstance(StudentProfileRepository.class.getClassLoader(),
                    new Class<?>[]{StudentProfileRepository.class}, (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "TestStudentProfileRepository";
                            default -> null;
                        };
                        if (method.getName().startsWith("findBy") || method.getName().equals("lockByUserId")) return Optional.empty();
                        return null;
                    });
        }
        @Bean com.hiretrack.repository.StudentEmailOtpChallengeRepository studentEmailOtpChallengeRepository() {
            return (com.hiretrack.repository.StudentEmailOtpChallengeRepository) Proxy.newProxyInstance(
                    com.hiretrack.repository.StudentEmailOtpChallengeRepository.class.getClassLoader(),
                    new Class<?>[]{com.hiretrack.repository.StudentEmailOtpChallengeRepository.class},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "TestStudentEmailOtpChallengeRepository";
                            default -> null;
                        };
                        if (method.getName().startsWith("findFirstBy")) return Optional.empty();
                        if (method.getName().startsWith("countBy")) return 0L;
                        if (method.getName().equals("save")) return args[0];
                        if (method.getReturnType() == int.class) return 0;
                        return null;
                    });
        }
        @Bean com.hiretrack.repository.StudentVerificationRequestRepository studentVerificationRequestRepository() {
            return (com.hiretrack.repository.StudentVerificationRequestRepository) Proxy.newProxyInstance(
                    com.hiretrack.repository.StudentVerificationRequestRepository.class.getClassLoader(),
                    new Class<?>[]{com.hiretrack.repository.StudentVerificationRequestRepository.class},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "TestStudentVerificationRequestRepository";
                            default -> null;
                        };
                        if (method.getName().equals("findAllByStatusOrderBySubmittedAtAsc"))
                            return new PageImpl<>(java.util.List.of(), (Pageable) args[1], 0);
                        if (method.getName().startsWith("findFirstBy")) return Optional.empty();
                        if (method.getName().equals("existsByStudentProfile_IdAndStatus")) return false;
                        if (method.getName().equals("save")) return args[0];
                        return null;
                    });
        }
        @Bean com.hiretrack.repository.StudentVerificationDocumentRepository studentVerificationDocumentRepository() {
            return (com.hiretrack.repository.StudentVerificationDocumentRepository) Proxy.newProxyInstance(
                    com.hiretrack.repository.StudentVerificationDocumentRepository.class.getClassLoader(),
                    new Class<?>[]{com.hiretrack.repository.StudentVerificationDocumentRepository.class},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "TestStudentVerificationDocumentRepository";
                            default -> null;
                        };
                        if (method.getName().startsWith("find")) return Optional.empty();
                        return null;
                    });
        }
        @Bean org.springframework.mail.javamail.JavaMailSender javaMailSender() {
            return new org.springframework.mail.javamail.JavaMailSenderImpl();
        }
        @Bean JobRepository jobRepository() {
            return (JobRepository) Proxy.newProxyInstance(JobRepository.class.getClassLoader(),
                    new Class<?>[]{JobRepository.class}, (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "TestJobRepository";
                            default -> null;
                        };
                        if (method.getName().equals("count") || method.getName().startsWith("countBy")) return 0L;
                        if (method.getName().equals("findAllByCompany_Id"))
                            return new PageImpl<>(java.util.List.of(), (Pageable) args[1], 0);
                        if (method.getName().equals("findById")) return Optional.empty();
                        if (method.getName().equals("findAll")) return new PageImpl<>(java.util.List.of(), (Pageable) args[0], 0);
                        return null;
                    });
        }
        @Bean ApplicationRepository applicationRepository() {
            return (ApplicationRepository) Proxy.newProxyInstance(ApplicationRepository.class.getClassLoader(),
                    new Class<?>[]{ApplicationRepository.class}, (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "TestApplicationRepository";
                            default -> null;
                        };
                        if (method.getName().equals("count") || method.getName().startsWith("countBy")) return 0L;
                        if (method.getName().equals("findById")) return Optional.empty();
                        if (method.getName().startsWith("findAllBy")) return java.util.List.of();
                        if (method.getName().equals("findAll")) return new PageImpl<>(java.util.List.of(), (Pageable) args[0], 0);
                        return null;
                    });
        }
        @Bean InterviewRepository interviewRepository() {
            return (InterviewRepository) Proxy.newProxyInstance(InterviewRepository.class.getClassLoader(),
                    new Class<?>[]{InterviewRepository.class}, (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "TestInterviewRepository";
                            default -> null;
                        };
                        if (method.getName().equals("count") || method.getName().startsWith("countBy")) return 0L;
                        if (method.getName().equals("findById")) return Optional.empty();
                        return null;
                    });
        }
        @Bean NotificationRepository notificationRepository() {
            return (NotificationRepository) Proxy.newProxyInstance(NotificationRepository.class.getClassLoader(),
                    new Class<?>[]{NotificationRepository.class}, (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "TestNotificationRepository";
                            default -> null;
                        };
                        if (method.getName().equals("save")) return args[0];
                        if (method.getName().equals("findById")) return Optional.empty();
                        if (method.getName().startsWith("findAllBy")) return java.util.List.of();
                        return null;
                    });
        }
    }

    static final class TestCompanyStore {
        private final Company company = new Company("Test Company");
        TestCompanyStore() {
            try {
                company.updateLegalDetails("Test Company Limited", com.hiretrack.entity.CompanyLegalForm.PRIVATE_LIMITED,
                        "A".repeat(21), null, "legal@test.example", "Registered Test Address", null);
                Field field = Company.class.getDeclaredField("id");
                field.setAccessible(true);
                field.set(company, 8L);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }

    @RestController
    static class ProbeController {
        @GetMapping("/security-probe/student")
        @PreAuthorize("hasRole('STUDENT')")
        String student() { return "student"; }

        @GetMapping("/security-probe/recruiter")
        @PreAuthorize("hasRole('RECRUITER')")
        String recruiter() { return "recruiter"; }

        @GetMapping("/security-probe/admin")
        @PreAuthorize("hasRole('ADMIN')")
        String admin() { return "admin"; }

        @PostMapping("/api/auth/login")
        String login() { return "public login"; }

        @PostMapping("/api/auth/register")
        String register() { return "public registration"; }
    }
}
