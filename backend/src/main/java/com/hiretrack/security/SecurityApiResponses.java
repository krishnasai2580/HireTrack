package com.hiretrack.security;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;
import com.hiretrack.exception.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;

final class SecurityApiResponses {
    private SecurityApiResponses() { }

    static void write(JsonMapper mapper, HttpServletRequest request, HttpServletResponse response,
            int status, String error, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), new ApiErrorResponse(Instant.now(), status, error,
                message, request.getRequestURI(), Map.of()));
    }
}