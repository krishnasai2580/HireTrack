package com.hiretrack.service;

/** Provider-neutral outbound email delivery used by transactional email workflows. */
public interface EmailSender {
    boolean isConfigured();

    void send(String to, String subject, String text);
}
