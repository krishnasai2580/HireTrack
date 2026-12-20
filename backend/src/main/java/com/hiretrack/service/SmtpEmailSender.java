package com.hiretrack.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Existing SMTP delivery path, selected by default for local development. */
@Component
@ConditionalOnProperty(prefix = "hiretrack.mail", name = "provider", havingValue = "smtp", matchIfMissing = true)
public class SmtpEmailSender implements EmailSender {
    private final JavaMailSender mailSender;
    private final String username;
    private final String password;

    public SmtpEmailSender(JavaMailSender mailSender,
            @Value("${spring.mail.username:}") String username,
            @Value("${spring.mail.password:}") String password) {
        this.mailSender = mailSender;
        this.username = username;
        this.password = password;
    }

    @Override
    public boolean isConfigured() {
        return mailSender != null && hasText(username) && hasText(password);
    }

    @Override
    public void send(String to, String subject, String text) {
        if (!isConfigured()) throw new EmailDeliveryException();
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(username);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        try {
            mailSender.send(message);
        } catch (RuntimeException exception) {
            throw new EmailDeliveryException();
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
