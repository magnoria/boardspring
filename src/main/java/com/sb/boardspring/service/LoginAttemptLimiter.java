package com.sb.boardspring.service;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/** Limits repeated failed login attempts for each account and client address pair. */
@Component
public class LoginAttemptLimiter {
    private static final int MAX_FAILURES = 5;
    private static final long WINDOW_MS = Duration.ofSeconds(15).toMillis();
    private static final long BLOCK_MS = Duration.ofSeconds(15).toMillis();
    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public void check(String email, String clientAddress) {
        long now = System.currentTimeMillis();
        State state = states.get(key(email, clientAddress));
        if (state != null && state.blockedUntil > now) {
            long seconds = Math.max(1, (state.blockedUntil - now + 999) / 1000);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "비밀번호를 여러 번 틀렸습니다. " + seconds + "초 후 다시 시도하세요.");
        }
    }

    public void failed(String email, String clientAddress) {
        long now = System.currentTimeMillis();
        states.compute(key(email, clientAddress), (ignored, previous) -> {
            State state = previous == null || now - previous.windowStarted >= WINDOW_MS
                    ? new State(now, 0, 0) : previous;
            int failures = state.failures + 1;
            return new State(state.windowStarted, failures,
                    failures >= MAX_FAILURES ? now + BLOCK_MS : state.blockedUntil);
        });
    }

    public void succeeded(String email, String clientAddress) {
        states.remove(key(email, clientAddress));
    }

    // 시간이 지난 기록을 지운다 → 없는 이메일로 계속 시도해도 메모리에 쌓이지 않게
    @Scheduled(fixedDelay = 30_000L)
    void cleanExpired() { cleanExpired(System.currentTimeMillis()); }

    void cleanExpired(long now) {
        states.values().removeIf(state -> state.blockedUntil <= now && now - state.windowStarted >= WINDOW_MS);
    }

    int size() { return states.size(); }

    private String key(String email, String address) {
        String normalizedEmail = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        String normalizedAddress = address == null ? "unknown" : address.strip();
        return normalizedEmail.length() + ":" + normalizedEmail + ":" + normalizedAddress;
    }

    private record State(long windowStarted, int failures, long blockedUntil) {}
}
