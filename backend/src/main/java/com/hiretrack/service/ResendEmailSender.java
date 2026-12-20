package com.hiretrack.service;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Resend's HTTPS Email API sender. Provider details and response bodies are never logged. */
@Component
@ConditionalOnProperty(prefix = "hiretrack.mail", name = "provider", havingValue = "resend")
public class ResendEmailSender implements EmailSender {
    private static final URI SEND_EMAIL_URI = URI.create("https://api.resend.com/emails");
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private final ResendHttpTransport transport;
    private final JsonMapper jsonMapper;
    private final String apiKey;
    private final String fromEmail;
    private final String fromName;

    public ResendEmailSender(ResendHttpTransport transport, JsonMapper jsonMapper,
            @Value("${app.mail.resend.api-key:}") String apiKey,
            @Value("${app.mail.resend.from-email:}") String fromEmail,
            @Value("${app.mail.resend.from-name:}") String fromName) {
        this.transport = transport;
        this.jsonMapper = jsonMapper;
        this.apiKey = apiKey;
        this.fromEmail = fromEmail;
        this.fromName = fromName;
    }

    @Override
    public boolean isConfigured() {
        return hasText(apiKey) && hasText(fromEmail) && hasText(fromName)
                && !containsLineBreak(fromEmail) && !containsLineBreak(fromName);
    }

    @Override
    public void send(String to, String subject, String text) {
        if (!isConfigured()) throw new EmailDeliveryException();
        try {
            String payload = jsonMapper.writeValueAsString(Map.of(
                    "from", fromName.trim() + " <" + fromEmail.trim() + ">",
                    "to", List.of(to),
                    "subject", subject,
                    "text", text));
            HttpRequest request = HttpRequest.newBuilder(SEND_EMAIL_URI)
                    .timeout(REQUEST_TIMEOUT)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();
            HttpResponse<String> response = transport.send(request);
            if (response == null || response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new EmailDeliveryException();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new EmailDeliveryException();
        } catch (EmailDeliveryException exception) {
            throw exception;
        } catch (Exception exception) {
            // Deliberately omit exception details, request headers and provider response bodies.
            throw new EmailDeliveryException();
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean containsLineBreak(String value) {
        return value != null && (value.contains("\r") || value.contains("\n"));
    }
}
