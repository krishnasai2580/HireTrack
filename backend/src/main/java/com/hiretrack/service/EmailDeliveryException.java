package com.hiretrack.service;

/** Safe delivery failure that deliberately omits provider response bodies and credentials. */
public class EmailDeliveryException extends RuntimeException {
    public EmailDeliveryException() {
        super("Email delivery failed.");
    }
}
