package com.hiretrack.exception;

public class PasswordEncodingUnavailableException extends IllegalStateException {
    public PasswordEncodingUnavailableException() {
        super("Password hashing is not configured yet. Add and review a PasswordEncoder bean before enabling registration.");
    }
}