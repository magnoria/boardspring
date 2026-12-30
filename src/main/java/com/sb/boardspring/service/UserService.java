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
import com.sb.boardspring.repository.PushSubscriptionRepository;
import com.sb.boardspring.repository.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private static final int MIN_PASSWORD = 8;
    private static final int MAX_NAME = 30;
    private static final int MAX_EMAIL = 254;
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final ActivityLogService activityLog;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptLimiter loginAttempts;
    private final NotificationService notifications;
    private final PushSubscriptionRepository pushDevices;

    // 포트폴리오 체험 계정 (DemoAccountInitializer 가 만들어 둠)
    @Value("${demo.enabled:true}")
    private boolean demoEnabled;

    @Value("${demo.email:demo@boardspring.demo}")
    private String demoEmail;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtUtil jwtUtil,
                       ActivityLogService activityLog, RefreshTokenService refreshTokens, LoginAttemptLimiter loginAttempts,
                       NotificationService notifications, PushSubscriptionRepository pushDevices){
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.activityLog = activityLog;
        this.refreshTokens = refreshTokens;
        this.loginAttempts = loginAttempts;
        this.notifications = notifications;
        this.pushDevices = pushDevices;
    }

    //회원가입
    public SignupResponse signup(SignupRequest request){
        String name = request.getName() == null ? "" : request.getName().strip();
        String email = normalizeEmail(request.getEmail());
        if (name.isEmpty() || name.length() > MAX_NAME) {
            throw new IllegalArgumentException("이름은 1~" + MAX_NAME + "자로 입력하세요.");
        }
        if (email.length() > MAX_EMAIL || !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("이메일 주소를 확인하세요. 예: name@example.com");
        }
        checkNewPassword("비밀번호", request.getPassword());
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("이미 존재하는 이메일입니다.");
        }
            User user = new User(name, email, passwordEncoder.encode(request.getPassword()));

            // 새 회원은 User 엔티티 기본값에 따라 PENDING(승인 대기) 상태로 저장됨
            User saveUser;
            try {
                saveUser = userRepository.save(user);
            } catch (DataIntegrityViolationException e) {
                // 같은 이메일의 신청 두 개가 동시에 와서 위의 확인을 함께 통과한 경우
                throw new IllegalArgumentException("이미 존재하는 이메일입니다.");
            }
            activityLog.record(ActivityLogService.USER, "SIGNUP", saveUser.getId(), "USER", saveUser.getId(),
                    "가입 신청 " + saveUser.getEmail());
            // 가입은 이미 저장됐으므로, 알림이 실패해도 신청한 사람에게 오류를 보이지 않는다
            try {
                notifications.signupRequested(saveUser);
            } catch (RuntimeException e) {
                log.warn("가입 신청 알림 저장 실패: 회원 {} ({})", saveUser.getId(), e.getMessage());
            }

            return new SignupResponse(
                    saveUser.getId(),
                    saveUser.getName(),
                    saveUser.getEmail(),
                    saveUser.getStatus().name(),
                    "가입 신청이 완료되었습니다. 관리자 승인 후 로그인할 수 있습니다."
            );
    }

    // 휴대폰 자판이 첫 글자를 대문자로 바꾸거나 빈칸이 붙어도 같은 이메일로 본다 (가입과 로그인이 같이 씀)
    private static String normalizeEmail(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }

    // 가입과 비밀번호 변경이 같은 규칙을 쓴다
    private static void checkNewPassword(String label, String password) {
        if (password == null || password.isBlank() || password.length() < MIN_PASSWORD) {
            throw new IllegalArgumentException(label + "는 " + MIN_PASSWORD + "자 이상으로 입력하세요.");
        }
        // BCrypt 는 72바이트까지만 사용한다 (한글은 한 글자가 3바이트)
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(label + "가 너무 깁니다. 영문 72자, 한글 24자 이하로 입력하세요.");
        }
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
        String email = normalizeEmail(request.getEmail());
        // 이메일일 수 없는 긴 글자는 실패 기록에 쌓지 않고 바로 거절한다
        if (email.length() > MAX_EMAIL) {
            throw new IllegalArgumentException("이메일 또는 비밀번호가 올바르지 않습니다.");
        }
        loginAttempts.check(email, clientAddress);
        // 실패도 기록 (누가 남의 계정을 계속 시도하는지 관리자가 볼 수 있게). 비밀번호는 절대 기록하지 않음
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            loginAttempts.failed(email, clientAddress);
            activityLog.recordAnonymous(ActivityLogService.USER, "LOGIN_FAIL", "없는 이메일: " + email);
            throw new IllegalArgumentException("이메일 또는 비밀번호가 올바르지 않습니다.");
        }

        boolean isMatch = request.getPassword() != null && passwordEncoder.matches(request.getPassword(), user.getPassword());

        if (!isMatch) {
            loginAttempts.failed(email, clientAddress);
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

        loginAttempts.succeeded(email, clientAddress);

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
        checkNewPassword("새 비밀번호", next);

        String attemptKey = "password-change:" + userId;   // 로그인 시도와 따로 센다
        loginAttempts.check(attemptKey, null);
        if (!passwordEncoder.matches(current, user.getPassword())) {
            loginAttempts.failed(attemptKey, null);
            throw new IllegalArgumentException("지금 비밀번호가 올바르지 않습니다.");
        }
        loginAttempts.succeeded(attemptKey, null);
        if (next.equals(current)) throw new IllegalArgumentException("지금과 다른 비밀번호를 입력하세요.");

        user.changePassword(passwordEncoder.encode(next));
        pushDevices.deleteByUser(userId);   // 다른 기기의 휴대폰 알림도 끊는다 (지금 기기는 화면이 다시 등록)
        String role = user.getRole() == null ? UserRole.USER.name() : user.getRole().name();
        RefreshTokenService.Pair pair = refreshTokens.issue(user, role);
        activityLog.record(ActivityLogService.USER, "PASSWORD_CHANGE", userId, "USER", userId, "비밀번호 변경");
        return pair;
    }
}
