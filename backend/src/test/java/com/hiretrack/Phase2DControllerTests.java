package com.hiretrack;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.time.Instant;
import com.hiretrack.dto.request.UserRegistrationRequest;
import com.hiretrack.dto.response.ApplicationResponse;
import com.hiretrack.dto.response.CompanyResponse;
import com.hiretrack.dto.response.UserResponse;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.ApplicationStatus;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.GlobalExceptionHandler;
import com.hiretrack.exception.PasswordEncodingUnavailableException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.service.ApplicationService;
import com.hiretrack.service.AuthenticationService;
import com.hiretrack.service.CompanyService;
import com.hiretrack.service.InterviewService;
import com.hiretrack.service.UserService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;

class Phase2DControllerTests {
    private static final LocalValidatorFactoryBean VALIDATOR = new LocalValidatorFactoryBean();

    @BeforeAll
    static void startValidator() {
        VALIDATOR.afterPropertiesSet();
    }

    @AfterAll
    static void closeValidator() {
        VALIDATOR.close();
    }

    @Test
    void registrationReturnsCreatedAndSafeUserDto() throws Exception {
        UserService users = new UserService(null, null) {
            @Override
            public UserResponse register(UserRegistrationRequest request) {
                return new UserResponse(9L, request.fullName(), request.email(), request.phone(), UserRole.STUDENT, AccountStatus.ACTIVE);
            }
        };
        mockMvc(new com.hiretrack.controller.AuthController(users, new AuthenticationService(null, null, null))).perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("""
                                {"fullName":"A Student","email":"student@example.com","password":"secure-password-123","phone":"555"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registrationReturnsServiceUnavailableUntilPasswordEncoderExists() throws Exception {
        UserService users = new UserService(null, null) {
            @Override
            public UserResponse register(UserRegistrationRequest request) {
                throw new PasswordEncodingUnavailableException();
            }
        };
        mockMvc(new com.hiretrack.controller.AuthController(users, new AuthenticationService(null, null, null))).perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("""
                                {"fullName":"A Student","email":"student@example.com","password":"secure-password-123"}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.message").value("Registration is unavailable until password encoding is configured."));
    }

    @Test
    void invalidRequestReturnsFieldValidationDetails() throws Exception {
        CompanyService companies = new CompanyService(null) {
            @Override
            public CompanyResponse create(com.hiretrack.dto.request.CompanyRequest request) {
                throw new AssertionError("Invalid request must not reach the service");
            }
        };
        mockMvc(new com.hiretrack.controller.CompanyController(companies)).perform(post("/api/companies")
                        .contentType("application/json")
                        .content("""
                                {"companyName":"   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.validationErrors.companyName").exists());
    }

    @Test
    void successfulGetReturnsCompanyAndMissingCompanyReturnsNotFound() throws Exception {
        CompanyService companies = new CompanyService(null) {
            @Override
            public CompanyResponse getVerifiedById(Long id) {
                if (id == 404L) throw new ResourceNotFoundException("Company not found: " + id);
                return new CompanyResponse(id, "Example Co", null, null, "Software", "Remote", VerificationStatus.VERIFIED, null);
            }

            @Override
            public List<CompanyResponse> findByVerificationStatus(VerificationStatus status) {
                return List.of(new CompanyResponse(3L, "Example Co", null, null, null, null, status, null));
            }
        };
        MockMvc mvc = mockMvc(new com.hiretrack.controller.CompanyController(companies));
        mvc.perform(get("/api/companies/12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.companyName").value("Example Co"));
        mvc.perform(get("/api/companies/404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.path").value("/api/companies/404"));
        mvc.perform(get("/api/companies/verified"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].verificationStatus").value("VERIFIED"));
    }

    @Test
    void duplicateApplicationReturnsConflictJson() throws Exception {
        ApplicationService applications = new ApplicationService(null, null, null, null, null) {
            @Override
            public ApplicationResponse applyForStudent(Long userId, com.hiretrack.dto.request.ApplicationRequest request) {
                throw new ConflictException("This student has already applied to this job.");
            }
        };
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject("student@example.com")
                .issuedAt(now).expiresAt(now.plusSeconds(300)).claim("uid", 5L)
                .claim("email", "student@example.com").claim("role", "STUDENT").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))));
        try {
            mockMvc(new com.hiretrack.controller.ApplicationController(applications)).perform(post("/api/applications")
                            .contentType("application/json")
                            .content("""
                                    {"jobId":8,"resumeUrl":"https://example.test/resume"}
                                    """))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.error").value("Conflict"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void interviewRequestRejectsPastDateBeforeCallingService() throws Exception {
        InterviewService interviews = new InterviewService(null, null, null, null) {
            @Override
            public com.hiretrack.dto.response.InterviewResponse createForRecruiter(Long userId,
                    com.hiretrack.dto.request.InterviewRequest request) {
                throw new AssertionError("A past interview date must not reach the service");
            }
        };
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject("recruiter@example.com")
                .issuedAt(now).expiresAt(now.plusSeconds(300)).claim("uid", 9L)
                .claim("email", "recruiter@example.com").claim("role", "RECRUITER").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))));
        try {
            mockMvc(new com.hiretrack.controller.InterviewController(interviews)).perform(post("/api/interviews")
                            .contentType("application/json")
                            .content("""
                                    {"applicationId":3,"interviewDate":"2000-01-01T12:00:00","interviewMode":"ONLINE"}
                                    """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.validationErrors.interviewDate").exists());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void malformedJsonReturnsBadRequestWithoutInternalDetails() throws Exception {
        mockMvc(new com.hiretrack.controller.AuthController(new UserService(null, null), new AuthenticationService(null, null, null)))
                .perform(post("/api/auth/register").contentType("application/json").content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The request contains invalid or malformed values."))
                .andExpect(jsonPath("$.stackTrace").doesNotExist());
    }

    private static MockMvc mockMvc(Object controller) {
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(VALIDATOR)
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
    }
}
