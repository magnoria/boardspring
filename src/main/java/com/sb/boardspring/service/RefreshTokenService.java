package com.sb.boardspring.service;

import com.sb.boardspring.entity.User;
import com.sb.boardspring.entity.UserRole;
import com.sb.boardspring.entity.UserStatus;
import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;

@Service
public class RefreshTokenService {
    private final UserRepository users;
    private final JwtUtil jwt;
    private final EntityManager entityManager;

    public RefreshTokenService(UserRepository users, JwtUtil jwt, EntityManager entityManager) {
        this.users = users;
        this.jwt = jwt;
        this.entityManager = entityManager;
    }

    public record Pair(String accessToken, String refreshToken) {}

    @Transactional
    public Pair issue(User user, String role) {
        String refresh = jwt.createRefreshToken(user.getId(), user.getEmail(), role, UUID.randomUUID().toString());
        user.setRefreshToken(hash(refresh), jwt.getRefreshExpiration());
        return new Pair(jwt.createToken(user.getId(), user.getEmail(), role), refresh);
    }

    // 비밀번호 로그인: 확인하는 사이 비밀번호가 바뀌었으면 옛 비밀번호로 로그인시키지 않는다
    @Transactional
    public Pair issueForLogin(User checked, String role) {
        String checkedPassword = checked.getPassword();
        User user = entityManager.find(User.class, checked.getId());
        // 이미 읽어 둔 값이 아니라 DB 의 지금 값을, 행을 잠그고 다시 읽는다
        if (user != null) entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || !Objects.equals(checkedPassword, user.getPassword()))
            throw new IllegalArgumentException("이메일 또는 비밀번호가 올바르지 않습니다.");
        return issue(user, role);
    }

    @Transactional
    public Pair rotate(String refresh) {
        try {
            Claims claims = jwt.parseToken(refresh);
            if (!"refresh".equals(claims.get("type", String.class))) throw new IllegalArgumentException();
            User user = users.findByIdForUpdate(Long.parseLong(claims.getSubject())).orElseThrow();
            if (user.getStatus() != UserStatus.APPROVED || user.getRefreshTokenExpiresAt() == null
                    || !user.getRefreshTokenExpiresAt().isAfter(java.time.Instant.now())
                    || user.getRefreshTokenHash() == null
                    || !MessageDigest.isEqual(hash(refresh).getBytes(StandardCharsets.US_ASCII),
                    user.getRefreshTokenHash().getBytes(StandardCharsets.US_ASCII))) {
                throw new IllegalArgumentException();
            }
            String role = user.getRole() == null ? UserRole.USER.name() : user.getRole().name();
            return issue(user, role);
        } catch (JwtException | IllegalArgumentException | NoSuchElementException exception) {
            // DB 장애 같은 서버 오류는 401 로 바꾸지 않는다 → 화면이 로그인 만료로 오해하지 않게
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 만료됐습니다. 다시 로그인하세요.");
        }
    }

    // 로그아웃: 이 브라우저의 토큰이 지금 유효한 토큰일 때만 폐기한다.
    // 체험 계정처럼 여러 사람이 쓰는 계정에서, 옛 쿠키의 로그아웃이 다른 사람의 로그인을 끊지 않게 함
    @Transactional
    public void revoke(String refresh) {
        if (refresh == null || refresh.isBlank()) return;
        Long userId;
        try {
            Claims claims = jwt.parseToken(refresh);
            if (!"refresh".equals(claims.get("type", String.class))) return;
            userId = Long.parseLong(claims.getSubject());
        } catch (JwtException | IllegalArgumentException exception) {
            return; // 만료·위조된 토큰은 폐기할 것이 없음 (쿠키는 컨트롤러가 지움)
        }
        users.clearRefreshToken(userId, hash(refresh));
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
