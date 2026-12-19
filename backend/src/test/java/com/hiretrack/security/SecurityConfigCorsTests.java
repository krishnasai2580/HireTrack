package com.hiretrack.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfigurationSource;

class SecurityConfigCorsTests {

    @Test
    void corsAllowsConfiguredFrontendOriginAndLocalDevelopmentOrigins() {
        CorsConfigurationSource source = new SecurityConfig()
                .corsConfigurationSource("https://hiretrack.example");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/health");

        assertThat(source.getCorsConfiguration(request).getAllowedOrigins())
                .containsExactly("http://localhost:5173", "http://127.0.0.1:5173", "https://hiretrack.example");
    }
}
