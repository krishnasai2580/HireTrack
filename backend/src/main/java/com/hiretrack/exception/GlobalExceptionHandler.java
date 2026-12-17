package com.hiretrack.exception;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> notFound(ResourceNotFoundException exception, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "Resource not found", exception.getMessage(), request, Map.of());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiErrorResponse> conflict(ConflictException exception, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "Conflict", exception.getMessage(), request, Map.of());
    }

    @ExceptionHandler(InvalidOperationException.class)
    public ResponseEntity<ApiErrorResponse> invalidOperation(InvalidOperationException exception, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Invalid operation", exception.getMessage(), request, Map.of());
    }

    @ExceptionHandler(PasswordEncodingUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> passwordEncodingUnavailable(HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable",
                "Registration is unavailable until password encoding is configured.", request, Map.of());
    }

    @ExceptionHandler(OtpDeliveryUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> otpDeliveryUnavailable(OtpDeliveryUnavailableException exception,
            HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable", exception.getMessage(), request, Map.of());
    }

    @ExceptionHandler(com.hiretrack.service.PrivateCompanyDocumentStorage.DocumentStorageException.class)
    public ResponseEntity<ApiErrorResponse> companyDocumentStorageUnavailable(HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable",
                "Company document storage is temporarily unavailable.", request, Map.of());
    }

    @ExceptionHandler(com.hiretrack.service.PrivateResumeStorage.ResumeStorageException.class)
    public ResponseEntity<ApiErrorResponse> resumeStorageUnavailable(HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable",
                "Resume storage is temporarily unavailable.", request, Map.of());
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> invalidCredentials(HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, "Unauthorized", "Invalid email or password.", request, Map.of());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> accessDenied(HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission to perform this action.", request, Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> validation(MethodArgumentNotValidException exception, HttpServletRequest request) {
        Map<String, String> details = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(fieldError ->
                details.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage()));
        return error(HttpStatus.BAD_REQUEST, "Validation failed", "One or more fields are invalid.", request, details);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiErrorResponse> malformedRequest(Exception exception, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Bad request", "The request contains invalid or malformed values.", request, Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> unexpected(HttpServletRequest request) {
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error",
                "The request could not be completed.", request, Map.of());
    }

    private ResponseEntity<ApiErrorResponse> error(HttpStatus status, String error, String message,
            HttpServletRequest request, Map<String, String> validationErrors) {
        ApiErrorResponse body = new ApiErrorResponse(Instant.now(), status.value(), error, message,
                request.getRequestURI(), validationErrors);
        return ResponseEntity.status(status).body(body);
    }
}
