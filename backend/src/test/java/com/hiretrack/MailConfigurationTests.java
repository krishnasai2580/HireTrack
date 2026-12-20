package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class MailConfigurationTests {
    @Test
    void applicationConfigurationReadsGmailSettingsFromExpectedEnvironmentVariables() throws IOException {
        Properties properties = new Properties();
        try (var input = getClass().getResourceAsStream("/application.properties")) {
            assertThat(input).isNotNull();
            properties.load(input);
        }

        assertThat(properties.getProperty("spring.mail.host")).isEqualTo("${MAIL_HOST:smtp.gmail.com}");
        assertThat(properties.getProperty("spring.mail.port")).isEqualTo("${MAIL_PORT:587}");
        assertThat(properties.getProperty("spring.mail.username")).isEqualTo("${MAIL_USERNAME:}");
        assertThat(properties.getProperty("spring.mail.password")).isEqualTo("${MAIL_PASSWORD:}");
        assertThat(properties.getProperty("spring.mail.properties.mail.smtp.auth"))
                .isEqualTo("${MAIL_SMTP_AUTH:true}");
        assertThat(properties.getProperty("spring.mail.properties.mail.smtp.starttls.enable"))
                .isEqualTo("${MAIL_SMTP_STARTTLS_ENABLE:true}");
        assertThat(properties.getProperty("hiretrack.mail.provider")).isEqualTo("${MAIL_PROVIDER:smtp}");
        assertThat(properties.getProperty("app.mail.resend.api-key")).isEqualTo("${RESEND_API_KEY:}");
        assertThat(properties.getProperty("app.mail.resend.from-email")).isEqualTo("${RESEND_FROM_EMAIL:}");
        assertThat(properties.getProperty("app.mail.resend.from-name")).isEqualTo("${RESEND_FROM_NAME:}");

        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("testMailEnvironment", Map.of(
                "MAIL_HOST", "smtp.gmail.com", "MAIL_PORT", "587", "MAIL_USERNAME", "test@example.test",
                "MAIL_PASSWORD", "test-only-value", "MAIL_SMTP_AUTH", "true",
                "MAIL_SMTP_STARTTLS_ENABLE", "true")));
        assertThat(environment.resolveRequiredPlaceholders(properties.getProperty("spring.mail.host")))
                .isEqualTo("smtp.gmail.com");
        assertThat(environment.resolveRequiredPlaceholders(properties.getProperty("spring.mail.port"))).isEqualTo("587");
        assertThat(environment.resolveRequiredPlaceholders(properties.getProperty("spring.mail.username")))
                .isEqualTo("test@example.test");
        assertThat(environment.resolveRequiredPlaceholders(properties.getProperty("spring.mail.password")))
                .isEqualTo("test-only-value");
        assertThat(environment.resolveRequiredPlaceholders(
                properties.getProperty("spring.mail.properties.mail.smtp.auth"))).isEqualTo("true");
        assertThat(environment.resolveRequiredPlaceholders(
                properties.getProperty("spring.mail.properties.mail.smtp.starttls.enable"))).isEqualTo("true");
    }

    @Test
    void springBootConfiguresJavaMailSenderFromResolvedGmailSettings() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
                .withPropertyValues(
                        "spring.mail.host=smtp.gmail.com",
                        "spring.mail.port=587",
                        "spring.mail.username=test@example.test",
                        "spring.mail.password=test-only-value",
                        "spring.mail.properties.mail.smtp.auth=true",
                        "spring.mail.properties.mail.smtp.starttls.enable=true",
                        "spring.mail.properties.mail.smtp.starttls.required=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(JavaMailSender.class);
                    JavaMailSenderImpl sender = context.getBean(JavaMailSenderImpl.class);
                    assertThat(sender.getHost()).isEqualTo("smtp.gmail.com");
                    assertThat(sender.getPort()).isEqualTo(587);
                    assertThat(sender.getUsername()).isEqualTo("test@example.test");
                    assertThat(sender.getJavaMailProperties().getProperty("mail.smtp.auth")).isEqualTo("true");
                    assertThat(sender.getJavaMailProperties().getProperty("mail.smtp.starttls.enable")).isEqualTo("true");
                    assertThat(sender.getJavaMailProperties().getProperty("mail.smtp.starttls.required")).isEqualTo("true");
                });
    }
}
