package com.sb.boardspring.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil {

    @Value("${jwt.secret}")
    private String secretKey;

    @Value("${jwt.expiration}")
    private long expiration;

    private SecretKey key;

    @PostConstruct
    public void init(){
        this.key = Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8));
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
