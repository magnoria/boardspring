package com.sb.boardspring.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil {

    private static final Logger log = LoggerFactory.getLogger(JwtUtil.class);

    // 값은 환경 변수 JWT_SECRET 에서 (application.properties 에는 비밀을 적지 않음)
    @Value("${jwt.secret:}")
    private String secretKey;

    @Value("${jwt.expiration}")
    private long expiration;

    @Value("${jwt.refresh-expiration:2592000000}")
    private long refreshExpiration;

    private SecretKey key;

    @PostConstruct
    public void init(){
        // JWT_SECRET 환경 변수가 없으면: 저장소에 적힌 키를 쓰지 않고, 켜질 때마다 무작위 키를 만든다
        //  → 안전하지만 서버를 재시작하면 기존 로그인(토큰)이 모두 풀림. 운영 서버는 꼭 JWT_SECRET 을 설정할 것
        if (secretKey == null || secretKey.isBlank()) {
            log.warn("JWT_SECRET 이 설정되지 않아 임시 키를 만듭니다. 재시작하면 로그인이 풀립니다. 운영에서는 JWT_SECRET 을 설정하세요.");
            this.key = Jwts.SIG.HS256.key().build();
            return;
        }
        byte[] bytes = secretKey.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET 은 32바이트(영문 32자) 이상이어야 합니다.");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
    }

    // role 을 토큰에 넣어 두면, 요청마다 DB 를 보지 않고도 관리자인지 알 수 있음
    // (대신 역할이 바뀌어도 이미 발급된 토큰은 만료(1시간)될 때까지 옛 역할을 가짐)
    public String createToken(Long userId, String email, String role){
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expiration); // 시간 설정

        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("email", email)
                .claim("role", role)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(key)
                .compact();
    } // token 생성

    public Claims parseToken(String token){ // 나중에 사용 및 수정을 하기위해서 함수로 만듬
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();

    }

    public String createRefreshToken(Long userId, String email, String role, String tokenId) {
        Date now = new Date();
        return Jwts.builder().subject(String.valueOf(userId)).claim("email", email)
                .claim("role", role).claim("type", "refresh").id(tokenId)
                .issuedAt(now).expiration(new Date(now.getTime() + refreshExpiration))
                .signWith(key).compact();
    }

    public java.time.Instant getRefreshExpiration() {
        return java.time.Instant.now().plusMillis(refreshExpiration);
    }

    public long getExpirationMillis() { return expiration; }

    public Long getUserId(String token){
        return Long.parseLong(parseToken(token).getSubject());
    }

    public String getRole(String token){
        return parseToken(token).get("role", String.class);
    }

    public String getEmail(String token){
        return parseToken(token).get("email", String.class);
    }


}
