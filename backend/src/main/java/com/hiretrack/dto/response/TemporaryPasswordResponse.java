package com.hiretrack.dto.response;

/** Returned once to the authenticated Admin for display/copy; never persisted or included in history. */
public record TemporaryPasswordResponse(String temporaryPassword) {
    @Override public String toString() { return "TemporaryPasswordResponse[temporaryPassword=[REDACTED]]"; }
}
