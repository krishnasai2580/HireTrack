package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;
import com.hiretrack.config.AdminBootstrapRunner;
import com.hiretrack.service.AdminBootstrapService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

class AdminBootstrapRunnerTests {

    @Test
    void skipsAdminBootstrapOnlyDuringExplicitDevelopmentPasswordReset() {
        AtomicInteger calls = new AtomicInteger();
        var service = new RecordingBootstrapService(calls);
        var environment = new MockEnvironment().withProperty("hiretrack.dev.student-password-reset.enabled", "true");
        environment.setActiveProfiles("dev");
        var runner = new AdminBootstrapRunner(service, environment);

        runner.run(new DefaultApplicationArguments(new String[0]));

        assertThat(calls).hasValue(0);
    }

    @Test
    void preservesAdminBootstrapDuringRegularStartup() {
        AtomicInteger calls = new AtomicInteger();
        var service = new RecordingBootstrapService(calls);
        var environment = new MockEnvironment();
        var runner = new AdminBootstrapRunner(service, environment);

        runner.run(new DefaultApplicationArguments(new String[0]));

        assertThat(calls).hasValue(1);
    }

    @Test
    void resetOptInWithoutDevProfileDoesNotSkipNormalBootstrap() {
        AtomicInteger calls = new AtomicInteger();
        var service = new RecordingBootstrapService(calls);
        var environment = new MockEnvironment()
                .withProperty("hiretrack.dev.student-password-reset.enabled", "true");

        new AdminBootstrapRunner(service, environment).run(new DefaultApplicationArguments(new String[0]));

        assertThat(calls).hasValue(1);
    }

    private static final class RecordingBootstrapService extends AdminBootstrapService {
        private final AtomicInteger calls;

        private RecordingBootstrapService(AtomicInteger calls) {
            super(null, null, null);
            this.calls = calls;
        }

        @Override
        public BootstrapResult bootstrap(String email, String fullName, String password) {
            calls.incrementAndGet();
            return BootstrapResult.NOT_CONFIGURED;
        }
    }
}
