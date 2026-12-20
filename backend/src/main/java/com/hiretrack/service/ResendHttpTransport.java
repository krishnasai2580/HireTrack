package com.hiretrack.service;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/** Small seam around the JDK HTTP client so Resend responses can be mocked in unit tests. */
@FunctionalInterface
public interface ResendHttpTransport {
    HttpResponse<String> send(HttpRequest request) throws IOException, InterruptedException;
}
