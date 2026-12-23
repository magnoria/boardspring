package com.sb.boardspring.service;

import com.sb.boardspring.dto.LoginRequest;
import com.sb.boardspring.dto.LoginResponse;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.entity.UserRole;
import com.sb.boardspring.entity.UserStatus;
import com.sb.boardspring.exception.ForbiddenException;
import com.sb.boardspring.dto.PasswordChangeRequest;
import com.sb.boardspring.dto.SignupRequest;
import com.sb.boardspring.dto.SignupResponse;
import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;

@Service
public class UserService {

    private static final int MIN_PASSWORD = 8;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final ActivityLogService activityLog;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptLimiter loginAttempts;

    // 포트폴리오 체험 계정 (DemoAccountInitializer 가 만들어 둠)
    @Value("${demo.enabled:true}")
    private boolean demoEnabled;

    @Value("${demo.email:demo@boardspring.demo}")
    private String demoEmail;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtUtil jwtUtil,
                       ActivityLogService activityLog, RefreshTokenService refreshTokens, LoginAttemptLimiter loginAttempts){
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.activityLog = activityLog;
        this.refreshTokens = refreshTokens;
        this.loginAttempts = loginAttempts;

    }

    //회원가입
    public SignupResponse signup(SignupRequest request){
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("이미 존재하는 이메일입니다.");
        }
            User user = new User(
                    request.getName(),
                    request.getEmail(),
                    passwordEncoder.encode(request.getPassword())
            );

            // 새 회원은 User 엔티티 기본값에 따라 PENDING(승인 대기) 상태로 저장됨
            User saveUser = userRepository.save(user);
            activityLog.record(ActivityLogService.USER, "SIGNUP", saveUser.getId(), "USER", saveUser.getId(),
                    "가입 신청 " + saveUser.getEmail());

            return new SignupResponse(
                    saveUser.getId(),
                    saveUser.getName(),
                    saveUser.getEmail(),
                    saveUser.getStatus().name(),
                    "가입 신청이 완료되었습니다. 관리자 승인 후 로그인할 수 있습니다."
            );
    }

    //로그인
    // 체험 로그인: 비밀번호 없이 "체험 계정" 토큰 발급 (일반 회원 권한만)
    public LoginResponse demoLogin() {
        if (!demoEnabled) {
            throw new ForbiddenException("지금은 체험 계정을 사용할 수 없습니다.");
        }
        User demo = userRepository.findByEmail(demoEmail)
                .orElseThrow(() -> new ForbiddenException("지금은 체험 계정을 사용할 수 없습니다."));
        // 관리자가 회원 관리에서 거절하면 체험 계정도 막힘 (끄는 스위치)
        if (demo.getStatus() != UserStatus.APPROVED) {
            throw new ForbiddenException("지금은 체험 계정을 사용할 수 없습니다.");
        }
        RefreshTokenService.Pair pair = refreshTokens.issue(demo, UserRole.USER.name());
        activityLog.record(ActivityLogService.USER, "DEMO_LOGIN", demo.getId(), "USER", demo.getId(), "체험 계정 로그인");
        return new LoginResponse(demo.getId(), demo.getName(), demo.getEmail(), UserRole.USER.name(),
                pair.accessToken(), pair.refreshToken(), "체험 계정으로 로그인했습니다.");
    }

    public LoginResponse login(LoginRequest request, String clientAddress) {
        loginAttempts.check(request.getEmail(), clientAddress);
        // 실패도 기록 (누가 남의 계정을 계속 시도하는지 관리자가 볼 수 있게). 비밀번호는 절대 기록하지 않음
        User user = userRepository.findByEmail(request.getEmail()).orElse(null);
        if (user == null) {
            loginAttempts.failed(request.getEmail(), clientAddress);
            activityLog.recordAnonymous(ActivityLogService.USER, "LOGIN_FAIL", "없는 이메일: " + request.getEmail());
            throw new IllegalArgumentException("이메일 또는 비밀번호가 올바르지 않습니다.");
        }

        boolean isMatch = request.getPassword() != null && passwordEncoder.matches(request.getPassword(), user.getPassword());

        if (!isMatch) {
            loginAttempts.failed(request.getEmail(), clientAddress);
            activityLog.record(ActivityLogService.USER, "LOGIN_FAIL", user.getId(), "USER", user.getId(), "비밀번호 틀림");
            throw new IllegalArgumentException("이메일 또는 비밀번호가 올바르지 않습니다.");

        }

        // 비밀번호가 맞은 "뒤에" 상태를 확인한다
        // (먼저 확인하면 비밀번호를 몰라도 그 이메일이 가입 신청했는지 알아낼 수 있음)
        if (user.getStatus() != UserStatus.APPROVED) {
            activityLog.record(ActivityLogService.USER, "LOGIN_FAIL", user.getId(), "USER", user.getId(),
                    user.getStatus() == UserStatus.REJECTED ? "거절된 계정" : "승인 대기 계정");
            if (user.getStatus() == UserStatus.REJECTED) {
                throw new ForbiddenException("가입이 거절된 계정입니다. 관리자에게 문의하세요.");
            }
            throw new ForbiddenException("관리자 승인 대기 중입니다. 승인 후 로그인할 수 있습니다.");
        }

        loginAttempts.succeeded(request.getEmail(), clientAddress);

        String role = user.getRole() == null ? UserRole.USER.name() : user.getRole().name();
        RefreshTokenService.Pair pair = refreshTokens.issueForLogin(user, role);
        activityLog.record(ActivityLogService.USER, "LOGIN", user.getId(), "USER", user.getId(),
                "ADMIN".equals(role) ? "관리자 로그인" : "로그인");

        return new LoginResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                role,
                pair.accessToken(),
                pair.refreshToken(),
                "로그인 성공"
        );

    }

    // 비밀번호 변경: 지금 비밀번호를 다시 확인한다. 갱신 토큰을 새로 발급하므로 다른 기기의 로그인은 이어지지 않는다
    @Transactional
    public RefreshTokenService.Pair changePassword(Long userId, PasswordChangeRequest request) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (demoEmail.equalsIgnoreCase(user.getEmail())) {
            throw new ForbiddenException("체험 계정의 비밀번호는 바꿀 수 없습니다.");
        }
        if (user.getStatus() != UserStatus.APPROVED) {
            throw new ForbiddenException("승인된 회원만 비밀번호를 바꿀 수 있습니다.");
        }
        String current = request.currentPassword() == null ? "" : request.currentPassword();
        String next = request.newPassword() == null ? "" : request.newPassword();
        if (next.isBlank() || next.length() < MIN_PASSWORD) {
            throw new IllegalArgumentException("새 비밀번호는 " + MIN_PASSWORD + "자 이상으로 입력하세요.");
        }
        // BCrypt 는 72바이트까지만 사용한다 (한글은 한 글자가 3바이트)
        if (next.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("새 비밀번호가 너무 깁니다. 영문 72자, 한글 24자 이하로 입력하세요.");
        }

        String attemptKey = "password-change:" + userId;   // 로그인 시도와 따로 센다
        loginAttempts.check(attemptKey, null);
        if (!passwordEncoder.matches(current, user.getPassword())) {
            loginAttempts.failed(attemptKey, null);
            throw new IllegalArgumentException("지금 비밀번호가 올바르지 않습니다.");
        }
        loginAttempts.succeeded(attemptKey, null);
        if (next.equals(current)) throw new IllegalArgumentException("지금과 다른 비밀번호를 입력하세요.");

        user.setPassword(passwordEncoder.encode(next));
        String role = user.getRole() == null ? UserRole.USER.name() : user.getRole().name();
        RefreshTokenService.Pair pair = refreshTokens.issue(user, role);
        activityLog.record(ActivityLogService.USER, "PASSWORD_CHANGE", userId, "USER", userId, "비밀번호 변경");
        return pair;
    }
}
