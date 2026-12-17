package com.hiretrack.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.context.event.EventListener;

/** One-shot, opt-in development utility for resetting only the designated HireTrack test student. */
@Component
@Profile("dev")
@ConditionalOnProperty(prefix = "hiretrack.dev.student-password-reset", name = "enabled", havingValue = "true")
public class DevelopmentStudentPasswordResetCommand {

    private final DevelopmentStudentPasswordResetService resetService;
    private final String configuredPassword;
    private final ConfigurableApplicationContext applicationContext;
    private final Environment environment;

    public DevelopmentStudentPasswordResetCommand(DevelopmentStudentPasswordResetService resetService,
            @Value("${HIRETRACK_DEV_STUDENT_RESET_PASSWORD:}") String configuredPassword,
            ConfigurableApplicationContext applicationContext, Environment environment) {
        this.resetService = resetService;
        this.configuredPassword = configuredPassword;
        this.applicationContext = applicationContext;
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady(ApplicationReadyEvent event) {
        if (!"none".equalsIgnoreCase(environment.getProperty("spring.main.web-application-type", "servlet"))) {
            throw new IllegalStateException(
                    "Run the one-time development reset with spring.main.web-application-type=none.");
        }
        // resetPassword is a transactional Spring service; its proxy commits before this call returns.
        resetService.resetPassword(configuredPassword);
        // ApplicationReadyEvent fires after every ApplicationRunner has completed. Close only after commit.
        SpringApplication.exit(applicationContext, () -> 0);
    }
}
