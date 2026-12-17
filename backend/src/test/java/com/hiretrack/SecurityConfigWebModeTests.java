package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;

import com.hiretrack.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfigurationSource;

class SecurityConfigWebModeTests {

    @Test
    void servletSecurityConfigurationIsSkippedInNonWebMode() {
        new ApplicationContextRunner()
                .withUserConfiguration(SecurityConfig.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(SecurityFilterChain.class);
                    assertThat(context).doesNotHaveBean(CorsConfigurationSource.class);
                });
    }
}
