package com.salespro.crm.security;

import com.salespro.crm.exception.TooManyAttemptsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Throttles repeated failed logins.
 *
 * Without this, nothing stops a script trying thousands of passwords
 * against a known email address. BCrypt makes each guess slow, but slow
 * is not the same as blocked.
 *
 * Attempts are counted per email and client address together, so one
 * attacker cannot lock a legitimate user out of their own account by
 * deliberately failing against their email from somewhere else.
 *
 * State is held in memory, which is correct for a single instance. Behind
 * more than one instance the counters would be per-instance and the
 * effective limit multiplied by the instance count; that deployment needs
 * a shared store such as Redis.
 */
@Component
public class LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptService.class);

    private static final int MAX_FAILURES = 5;
    private static final Duration LOCKOUT = Duration.ofMinutes(15);

    /** Safety valve so a flood of unique keys cannot exhaust memory. */
    private static final int MAX_TRACKED_KEYS = 10_000;

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    private static final class Attempt {
        private final AtomicInteger failures = new AtomicInteger();
        private volatile Instant lastFailure = Instant.now();
        private volatile Instant lockedUntil;
    }

    /** Throws 429 if this email and address are currently locked out. */
    public void assertNotBlocked(String email, String clientAddress) {
        Attempt attempt = attempts.get(key(email, clientAddress));
        if (attempt == null || attempt.lockedUntil == null) {
            return;
        }

        Instant now = Instant.now();
        if (now.isBefore(attempt.lockedUntil)) {
            long secondsLeft = Duration.between(now, attempt.lockedUntil).toSeconds();
            throw new TooManyAttemptsException(
                    "Too many failed login attempts. Try again in " + Math.max(1, secondsLeft / 60 + 1)
                            + " minute(s).");
        }

        // Lockout expired: clear the slate rather than leaving it locked.
        attempts.remove(key(email, clientAddress));
    }

    public void onFailure(String email, String clientAddress) {
        purgeIfOversized();

        String key = key(email, clientAddress);
        Attempt attempt = attempts.computeIfAbsent(key, k -> new Attempt());

        // A failure after a long gap starts a fresh count, so an honest
        // user who mistypes once a month is never locked out.
        if (Duration.between(attempt.lastFailure, Instant.now()).compareTo(LOCKOUT) > 0) {
            attempt.failures.set(0);
        }

        attempt.lastFailure = Instant.now();
        int failures = attempt.failures.incrementAndGet();

        if (failures >= MAX_FAILURES) {
            attempt.lockedUntil = Instant.now().plus(LOCKOUT);
            // The email is not logged: the address and count are what
            // matter operationally, and this line is security-relevant.
            log.warn("Login locked out for {} minutes after {} failures from {}",
                    LOCKOUT.toMinutes(), failures, clientAddress);
        }
    }

    /** A successful login clears the counter for that email and address. */
    public void onSuccess(String email, String clientAddress) {
        attempts.remove(key(email, clientAddress));
    }

    private String key(String email, String clientAddress) {
        return (email == null ? "" : email.trim().toLowerCase()) + "|" + clientAddress;
    }

    /** Drops entries whose lockout window has long passed. */
    private void purgeIfOversized() {
        if (attempts.size() < MAX_TRACKED_KEYS) {
            return;
        }
        Instant cutoff = Instant.now().minus(LOCKOUT);
        attempts.entrySet().removeIf(entry -> entry.getValue().lastFailure.isBefore(cutoff));
    }
}
