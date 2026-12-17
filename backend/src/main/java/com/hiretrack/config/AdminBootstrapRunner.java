package com.hiretrack.config;

import com.hiretrack.service.AdminBootstrapService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/** Reads bootstrap credentials from the process environment once during application startup. */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {
    private static final String EMAIL = "BOOTSTRAP_ADMIN_EMAIL";
    private static final String FULL_NAME = "BOOTSTRAP_ADMIN_FULL_NAME";
    private static final String PASSWORD = "BOOTSTRAP_ADMIN_PASSWORD";

    private final AdminBootstrapService bootstrapService;
    private final Environment environment;

    public AdminBootstrapRunner(AdminBootstrapService bootstrapService, Environment environment) {
        this.bootstrapService = bootstrapService;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean resetMode = environment.acceptsProfiles(Profiles.of("dev"))
                && environment.getProperty("hiretrack.dev.student-password-reset.enabled", Boolean.class, false);
        if (resetMode) return;

        AdminBootstrapService.BootstrapResult result = bootstrapService.bootstrap(
                System.getenv(EMAIL), System.getenv(FULL_NAME), System.getenv(PASSWORD));
        if (result == AdminBootstrapService.BootstrapResult.CREATED) {
            System.out.println("Initial administrator account provisioned.");
        } else if (result == AdminBootstrapService.BootstrapResult.ALREADY_ADMIN) {
            System.out.println("Initial administrator account already exists; no changes made.");
        }
    }
}
