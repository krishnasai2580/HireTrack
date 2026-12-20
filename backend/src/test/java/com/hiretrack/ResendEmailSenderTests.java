package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.hiretrack.service.EmailDeliveryException;
import com.hiretrack.service.ResendEmailSender;
import com.hiretrack.service.ResendHttpTransport;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.SSLSession;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ResendEmailSenderTests {
    private static final String TEST_KEY = "test-only-resend-key";

    @Test
    void sendsAResendHttpsRequestAndAcceptsSuccessfulApiResponse() {
        AtomicReference<HttpRequest> captured = new AtomicReference<>();
        ResendEmailSender sender = new ResendEmailSender(request -> {
            captured.set(request);
            return response(200);
        }, JsonMapper.builder().build(), TEST_KEY, "verified@example.test", "HireTrack Test");

        assertThat(sender.isConfigured()).isTrue();
        sender.send("student@example.test", "Verification code", "Your code is 123456.");

        assertThat(captured.get().uri()).isEqualTo(URI.create("https://api.resend.com/emails"));
        assertThat(captured.get().method()).isEqualTo("POST");
        assertThat(captured.get().headers().firstValue("Authorization")).contains("Bearer " + TEST_KEY);
        assertThat(captured.get().headers().firstValue("Content-Type")).contains("application/json");
        assertThat(captured.get().timeout()).contains(java.time.Duration.ofSeconds(10));
    }

    @Test
    void rejectsResendErrorResponseWithoutTreatingItAsDelivered() {
        ResendEmailSender sender = new ResendEmailSender(request -> response(422),
                JsonMapper.builder().build(), TEST_KEY, "verified@example.test", "HireTrack Test");

        assertThatThrownBy(() -> sender.send("student@example.test", "Subject", "Body"))
                .isInstanceOf(EmailDeliveryException.class);
    }

    @Test
    void convertsTransportFailuresToSafeDeliveryFailure() {
        ResendEmailSender sender = new ResendEmailSender(request -> { throw new IOException("sensitive transport detail"); },
                JsonMapper.builder().build(), TEST_KEY, "verified@example.test", "HireTrack Test");

        assertThatThrownBy(() -> sender.send("student@example.test", "Subject", "Body"))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessage("Email delivery failed.")
                .hasNoCause();
    }

    @Test
    void convertsHttpTimeoutToSafeDeliveryFailure() {
        ResendEmailSender sender = new ResendEmailSender(request -> { throw new HttpTimeoutException("timeout"); },
                JsonMapper.builder().build(), TEST_KEY, "verified@example.test", "HireTrack Test");

        assertThatThrownBy(() -> sender.send("student@example.test", "Subject", "Body"))
                .isInstanceOf(EmailDeliveryException.class)
                .hasNoCause();
    }

    @Test
    void refusesToSendWhenProviderConfigurationIsIncompleteOrHasHeaderInjection() {
        AtomicReference<HttpRequest> sent = new AtomicReference<>();
        ResendHttpTransport transport = request -> { sent.set(request); return response(200); };
        ResendEmailSender noKey = new ResendEmailSender(transport, JsonMapper.builder().build(), "", "verified@example.test", "HireTrack");
        ResendEmailSender badName = new ResendEmailSender(transport, JsonMapper.builder().build(), TEST_KEY,
                "verified@example.test", "HireTrack\nInjected");

        assertThat(noKey.isConfigured()).isFalse();
        assertThatThrownBy(() -> noKey.send("student@example.test", "Subject", "Body"))
                .isInstanceOf(EmailDeliveryException.class);
        assertThat(badName.isConfigured()).isFalse();
        assertThat(sent.get()).isNull();
    }

    private static HttpResponse<String> response(int status) {
        return new FakeResponse(status);
    }

    private record FakeResponse(int statusCode) implements HttpResponse<String> {
        @Override public HttpRequest request() { return null; }
        @Override public Optional<HttpResponse<String>> previousResponse() { return Optional.empty(); }
        @Override public HttpHeaders headers() { return HttpHeaders.of(Map.of(), (name, value) -> true); }
        @Override public String body() { return "{}"; }
        @Override public Optional<SSLSession> sslSession() { return Optional.empty(); }
        @Override public URI uri() { return URI.create("https://api.resend.com/emails"); }
        @Override public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }
    }
}
