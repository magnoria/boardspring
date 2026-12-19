package com.sb.boardspring.service;

import com.sb.boardspring.entity.User;
import com.sb.boardspring.entity.UserRole;
import com.sb.boardspring.entity.UserStatus;
import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.repository.UserRepository;
import io.jsonwebtoken.Claims;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RefreshTokenService {
    private final UserRepository users;
    private final JwtUtil jwt;

    public RefreshTokenService(UserRepository users, JwtUtil jwt) {
        this.users = users;
        this.jwt = jwt;
    }

    public record Pair(String accessToken, String refreshToken) {}

    @Transactional
    public Pair issue(User user, String role) {
        String refresh = jwt.createRefreshToken(user.getId(), user.getEmail(), role, UUID.randomUUID().toString());
        user.setRefreshToken(hash(refresh), jwt.getRefreshExpiration());
        return new Pair(jwt.createToken(user.getId(), user.getEmail(), role), refresh);
    }

    @Transactional
    public Pair rotate(String refresh) {
        try {
            Claims claims = jwt.parseToken(refresh);
            if (!"refresh".equals(claims.get("type", String.class))) throw new IllegalArgumentException();
            User user = users.findById(Long.parseLong(claims.getSubject())).orElseThrow();
            if (user.getStatus() != UserStatus.APPROVED || user.getRefreshTokenExpiresAt() == null
                    || !user.getRefreshTokenExpiresAt().isAfter(java.time.Instant.now())
                    || user.getRefreshTokenHash() == null
                    || !MessageDigest.isEqual(hash(refresh).getBytes(StandardCharsets.US_ASCII),
                    user.getRefreshTokenHash().getBytes(StandardCharsets.US_ASCII))) {
                throw new IllegalArgumentException();
            }
            String role = user.getRole() == null ? UserRole.USER.name() : user.getRole().name();
            return issue(user, role);
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 만료됐습니다. 다시 로그인하세요.");
        }
    }

    @Transactional
    public void revoke(Long userId) {
        users.findById(userId).ifPresent(user -> user.setRefreshToken(null, null));
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
