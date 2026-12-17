package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import com.hiretrack.service.DevelopmentStudentPasswordResetCommand;
import com.hiretrack.service.DevelopmentStudentPasswordResetService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

class DevelopmentStudentPasswordResetLifecycleTests {

    private static final String TEST_PASSWORD = "test-only-password-value";

    @Test
    void waitsForApplicationReadyThenResetsAndClosesContext() {
        new ApplicationContextRunner()
                .withUserConfiguration(ResetCommandTestConfiguration.class)
                .withPropertyValues(
                        "spring.main.web-application-type=none",
                        "hiretrack.dev.student-password-reset.enabled=true",
                        "HIRETRACK_DEV_STUDENT_RESET_PASSWORD=" + TEST_PASSWORD)
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("dev"))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var service = context.getBean(RecordingResetService.class);
                    assertThat(service.calls).hasValue(0);

                    context.publishEvent(new ApplicationReadyEvent(
                            new SpringApplication(), new String[0], context, Duration.ZERO));

                    assertThat(service.calls).hasValue(1);
                    assertThat(service.completedBeforeClose).isTrue();
                    assertThat(context.isActive()).isFalse();
                });
    }

    @Test
    void keepsContextOpenWhenResetFails() {
        new ApplicationContextRunner()
                .withUserConfiguration(ResetCommandTestConfiguration.class)
                .withPropertyValues(
                        "spring.main.web-application-type=none",
                        "hiretrack.dev.student-password-reset.enabled=true",
                        "HIRETRACK_DEV_STUDENT_RESET_PASSWORD=" + TEST_PASSWORD)
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("dev"))
                .run(context -> {
                    var service = context.getBean(RecordingResetService.class);
                    service.fail = true;
                    var event = new ApplicationReadyEvent(
                            new SpringApplication(), new String[0], context, Duration.ZERO);

                    assertThatThrownBy(() -> context.publishEvent(event))
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessage("test reset failure");
                    assertThat(service.calls).hasValue(1);
                    assertThat(context.isActive()).isTrue();
                });
    }

    @Test
    void resetCommandIsNotRegisteredWithoutDevProfileAndExplicitOptIn() {
        new ApplicationContextRunner()
                .withUserConfiguration(ResetCommandTestConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(DevelopmentStudentPasswordResetCommand.class);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @Import(DevelopmentStudentPasswordResetCommand.class)
    static class ResetCommandTestConfiguration {
        @Bean
        RecordingResetService resetService() {
            return new RecordingResetService();
        }
    }

    static final class RecordingResetService extends DevelopmentStudentPasswordResetService {
        final AtomicInteger calls = new AtomicInteger();
        boolean fail;
        boolean completedBeforeClose;

        RecordingResetService() {
            super(null, null);
        }

        @Override
        public void resetPassword(String password) {
            calls.incrementAndGet();
            if (fail) throw new IllegalStateException("test reset failure");
            completedBeforeClose = true;
        }
    }
}
