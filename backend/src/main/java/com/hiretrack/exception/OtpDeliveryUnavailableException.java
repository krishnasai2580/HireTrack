package com.hiretrack.exception;

public class OtpDeliveryUnavailableException extends RuntimeException {
    public OtpDeliveryUnavailableException() {
        super("Email verification is temporarily unavailable. Please try again later.");
    }
}
