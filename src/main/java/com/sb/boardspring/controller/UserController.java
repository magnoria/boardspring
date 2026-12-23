package com.sb.boardspring.controller;

import com.sb.boardspring.dto.LoginRequest;
import com.sb.boardspring.dto.LoginResponse;
import com.sb.boardspring.dto.PasswordChangeRequest;
import com.sb.boardspring.dto.SignupRequest;
import com.sb.boardspring.dto.SignupResponse;
import com.sb.boardspring.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import com.sb.boardspring.service.RefreshTokenService;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final RefreshTokenService refreshTokens;

    public UserController(UserService userService, RefreshTokenService refreshTokens){
        this.userService = userService;
        this.refreshTokens = refreshTokens;
    }
    // 회원가입
    @PostMapping("/signup")
    public ResponseEntity<SignupResponse> signup(@RequestBody SignupRequest request){
        SignupResponse response = userService.signup(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // 체험 로그인 (포트폴리오 방문자용 — 비밀번호 없이 체험 계정으로)
    @PostMapping("/demo-login")
    public ResponseEntity<LoginResponse> demoLogin(HttpServletResponse response){
        return withRefreshCookie(ResponseEntity.ok(userService.demoLogin()), response);
    }

    //로그인
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse){
        LoginResponse response = userService.login(request, httpRequest.getRemoteAddr());
        return withRefreshCookie(ResponseEntity.status(HttpStatus.OK).body(response), httpResponse);
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(HttpServletRequest request, HttpServletResponse response) {
        String refresh = extractRefresh(request);
        RefreshTokenService.Pair pair = refreshTokens.rotate(refresh);
        response.addHeader("Set-Cookie", refreshCookie(pair.refreshToken()).toString());
        return ResponseEntity.ok(java.util.Map.of("token", pair.accessToken()));
    }

    // 비밀번호 변경 (로그인 필요). 새 토큰을 돌려주어 이 브라우저는 로그인이 이어진다
    @PutMapping("/password")
    public ResponseEntity<?> changePassword(@AuthenticationPrincipal Long userId,
            @RequestBody PasswordChangeRequest request, HttpServletResponse response) {
        RefreshTokenService.Pair pair = userService.changePassword(userId, request);
        response.addHeader("Set-Cookie", refreshCookie(pair.refreshToken()).toString());
        return ResponseEntity.ok(java.util.Map.of("token", pair.accessToken()));
    }

    // 갱신 쿠키만으로 처리한다 → 접속 토큰이 이미 만료됐어도 로그아웃할 수 있음
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = "boardspring_refresh", required = false) String refresh, HttpServletResponse response) {
        // 쿠키가 온 요청에만 처리한다 → 다른 사이트가 보낸 폼(쿠키가 안 실림)으로는 로그아웃시킬 수 없음
        if (refresh == null) return ResponseEntity.noContent().build();
        // 폐기가 실패하면(DB 오류) 쿠키를 남겨 둔다 → 화면에서 다시 시도할 수 있음
        refreshTokens.revoke(refresh);
        response.addHeader("Set-Cookie", ResponseCookie.from("boardspring_refresh", "")
                .httpOnly(true).secure(true).sameSite("Lax").path("/api/users")
                .maxAge(java.time.Duration.ZERO).build().toString());
        return ResponseEntity.noContent().build();
    }

    private <T> ResponseEntity<T> withRefreshCookie(ResponseEntity<T> result, HttpServletResponse response) {
        T body = result.getBody();
        if (body instanceof LoginResponse login) {
            response.addHeader("Set-Cookie", refreshCookie(login.getRefreshToken()).toString());
        }
        return result;
    }

    private String extractRefresh(HttpServletRequest request) {
        if (request.getCookies() != null) for (Cookie cookie : request.getCookies())
            if ("boardspring_refresh".equals(cookie.getName())) return cookie.getValue();
        throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }

    private ResponseCookie refreshCookie(String value) {
        return ResponseCookie.from("boardspring_refresh", value).httpOnly(true).secure(true)
                .sameSite("Lax").path("/api/users").maxAge(java.time.Duration.ofDays(30)).build();
    }
}
