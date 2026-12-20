package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;

import com.hiretrack.service.EmailSender;
import com.hiretrack.service.JdkResendHttpTransport;
import com.hiretrack.service.ResendEmailSender;
import com.hiretrack.service.SmtpEmailSender;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import tools.jackson.databind.json.JsonMapper;

class EmailProviderConfigurationTests {
    private final ApplicationContextRunner providers = new ApplicationContextRunner()
            .withUserConfiguration(SmtpEmailSender.class, ResendEmailSender.class, JdkResendHttpTransport.class)
            .withBean(JavaMailSender.class, JavaMailSenderImpl::new)
            .withBean(JsonMapper.class, JsonMapper.builder()::build);

    @Test
    void defaultsToExistingSmtpProvider() {
        providers.withPropertyValues("spring.mail.username=sender@example.test", "spring.mail.password=test-only")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(EmailSender.class);
                    assertThat(context).hasSingleBean(SmtpEmailSender.class);
                    assertThat(context).doesNotHaveBean(ResendEmailSender.class);
                });
    }

    @Test
    void selectsResendWithoutCreatingAnSmtpSender() {
        providers.withPropertyValues(
                        "hiretrack.mail.provider=resend",
                        "app.mail.resend.api-key=test-only-key",
                        "app.mail.resend.from-email=sender@example.test",
                        "app.mail.resend.from-name=HireTrack")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(EmailSender.class);
                    assertThat(context).hasSingleBean(ResendEmailSender.class);
                    assertThat(context).doesNotHaveBean(SmtpEmailSender.class);
                });
    }
}
