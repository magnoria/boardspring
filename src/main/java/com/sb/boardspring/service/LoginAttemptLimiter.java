package com.sb.boardspring.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/** Limits repeated failed login attempts per normalized account and client address. */
@Component
public class LoginAttemptLimiter {
    private static final int MAX_FAILURES = 5;
    private static final long WINDOW_MS = Duration.ofSeconds(15).toMillis();
    private static final long BLOCK_MS = Duration.ofSeconds(15).toMillis();
    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public void check(String email, String clientAddress) {
        long now = System.currentTimeMillis();
        for (String key : keys(email, clientAddress)) {
            State state = states.get(key);
            if (state != null && state.blockedUntil > now) {
                long seconds = Math.max(1, (state.blockedUntil - now + 999) / 1000);
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "로그인 시도가 너무 많습니다. " + seconds + "초 후 다시 시도하세요.");
            }
        }
    }

    public void failed(String email, String clientAddress) {
        long now = System.currentTimeMillis();
        for (String key : keys(email, clientAddress)) {
            states.compute(key, (ignored, previous) -> {
                State state = previous == null || now - previous.windowStarted >= WINDOW_MS
                        ? new State(now, 0, 0) : previous;
                int failures = state.failures + 1;
                return new State(state.windowStarted, failures,
                        failures >= MAX_FAILURES ? now + BLOCK_MS : state.blockedUntil);
            });
        }
    }

    public void succeeded(String email, String clientAddress) {
        for (String key : keys(email, clientAddress)) states.remove(key);
    }

    private String[] keys(String email, String address) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase();
        String normalizedAddress = address == null ? "unknown" : address;
        return new String[]{"email:" + normalizedEmail, "ip:" + normalizedAddress};
    }

    private record State(long windowStarted, int failures, long blockedUntil) {}
}
