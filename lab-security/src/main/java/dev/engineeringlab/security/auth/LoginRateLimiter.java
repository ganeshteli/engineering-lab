package dev.engineeringlab.security.auth;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class LoginRateLimiter {
    private static final int MAX_FAILURES = 5;
    private static final Duration LOCKOUT = Duration.ofMinutes(15);
    private final Map<String, Entry> attempts = new ConcurrentHashMap<>();
    private final Clock clock = Clock.systemUTC();

    public boolean isLocked(HttpServletRequest request) {
        evictExpired();
        Entry entry = attempts.get(clientIp(request));
        return entry != null && entry.lockedUntil != null
                && entry.lockedUntil.isAfter(Instant.now(clock));
    }

    public void recordFailure(HttpServletRequest request) {
        evictExpired();
        String ip = clientIp(request);
        Entry entry = attempts.compute(ip, (key, current) -> current == null ? new Entry() : current);
        entry.failures++;
        entry.updatedAt = Instant.now(clock);
        if (entry.failures >= MAX_FAILURES) {
            entry.lockedUntil = Instant.now(clock).plus(LOCKOUT);
        }
    }

    public void recordSuccess(HttpServletRequest request) {
        attempts.remove(clientIp(request));
    }

    private void evictExpired() {
        Instant now = Instant.now(clock);
        Iterator<Map.Entry<String, Entry>> iterator = attempts.entrySet().iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next().getValue();
            Instant expiry = entry.lockedUntil != null ? entry.lockedUntil : entry.updatedAt.plus(LOCKOUT);
            if (expiry.isBefore(now)) {
                iterator.remove();
            }
        }
    }

    public String clientIp(HttpServletRequest request) {
        String forwarding = request.getHeader("CF-Connecting-IP");
        if (forwarding != null && !forwarding.isBlank()) {
            int comma = forwarding.indexOf(',');
            return comma >= 0 ? forwarding.substring(0, comma).trim() : forwarding.trim();
        }
        return request.getRemoteAddr();
    }

    private static final class Entry {
        private int failures;
        private Instant lockedUntil;
        private Instant updatedAt = Instant.now();
    }
}
