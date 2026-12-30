package com.sb.boardspring.controller;

import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.service.PushService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/me/push")
@RequiredArgsConstructor
public class PushController {
    private final PushService push;
    private final JwtUtil jwt;

    public record Settings(String publicKey) {}
    public record Keys(String p256dh, String auth) {}
    public record Device(String endpoint, Keys keys) {}

    @GetMapping
    public Settings settings() { return new Settings(push.publicKey()); }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void register(@AuthenticationPrincipal Long userId, @RequestHeader("Authorization") String authorization,
                         @RequestBody Device device) {
        Keys keys = device.keys() == null ? new Keys(null, null) : device.keys();
        Instant issuedAt = jwt.parseToken(authorization.substring("Bearer ".length())).getIssuedAt().toInstant();
        // 같은 기기의 등록 두 개가 겹치면 DB 중복 오류가 나고, 그 오류 기록에 기기 주소가 찍힌다 → 하나씩 처리
        synchronized (this) {
            push.register(userId, issuedAt, device.endpoint(), keys.p256dh(), keys.auth());
        }
    }
}
