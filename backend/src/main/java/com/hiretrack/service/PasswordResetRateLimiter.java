package com.hiretrack.service;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

/** Per-process fixed-window throttles. Keys supplied by the service are HMAC digests, never raw emails. */
@Component
public class PasswordResetRateLimiter {
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public PasswordResetRateLimiter() { this(Clock.systemUTC()); }
    public PasswordResetRateLimiter(Clock clock) { this.clock = clock; }

    public boolean allow(String key, int maximum, Duration duration) {
        long now = clock.millis();
        AtomicBoolean accepted = new AtomicBoolean();
        windows.compute(key, (ignored, old) -> {
            if (old == null || now - old.startedAt >= duration.toMillis()) {
                accepted.set(true);
                return new Window(now, 1);
            }
            if (old.count >= maximum) return old;
            accepted.set(true);
            return new Window(old.startedAt, old.count + 1);
        });
        if (windows.size() > 10_000) windows.entrySet().removeIf(entry -> now - entry.getValue().startedAt > Duration.ofHours(2).toMillis());
        return accepted.get();
    }

    private record Window(long startedAt, int count) { }
}
