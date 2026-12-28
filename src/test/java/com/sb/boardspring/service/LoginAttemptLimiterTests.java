package com.sb.boardspring.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoginAttemptLimiterTests {
    @Test
    void blocksOnlyTheSameAccountAndAddressPair() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter();
        for (int i = 0; i < 5; i++) limiter.failed("Test@Example.com", "192.0.2.1");

        ResponseStatusException blocked = assertThrows(ResponseStatusException.class,
                () -> limiter.check("test@example.com", "192.0.2.1"));
        assertEquals(429, blocked.getStatusCode().value());
        limiter.check("other@example.com", "192.0.2.1");
        limiter.check("test@example.com", "192.0.2.2");
    }

    @Test
    void successfulLoginClearsOnlyItsOwnFailures() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter();
        for (int i = 0; i < 4; i++) limiter.failed("test@example.com", "192.0.2.1");
        for (int i = 0; i < 5; i++) limiter.failed("other@example.com", "192.0.2.1");
        limiter.succeeded("test@example.com", "192.0.2.1");
        for (int i = 0; i < 4; i++) limiter.failed("test@example.com", "192.0.2.1");
        limiter.check("test@example.com", "192.0.2.1");
        assertThrows(ResponseStatusException.class,
                () -> limiter.check("other@example.com", "192.0.2.1"));
    }

    @Test
    void forgetsOldFailuresButKeepsActiveBlocks() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter();
        for (int i = 0; i < 5; i++) limiter.failed("blocked@example.com", "192.0.2.1");
        limiter.failed("once@example.com", "192.0.2.1");

        limiter.cleanExpired(System.currentTimeMillis());
        assertEquals(2, limiter.size());
        assertThrows(ResponseStatusException.class, () -> limiter.check("blocked@example.com", "192.0.2.1"));
        limiter.cleanExpired(System.currentTimeMillis() + 15_001);
        assertEquals(0, limiter.size());
    }
}
