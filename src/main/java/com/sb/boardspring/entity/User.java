package com.sb.boardspring.entity;

import jakarta.persistence.*;

import org.hibernate.annotations.DynamicUpdate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// 바뀐 열만 저장한다 → 토큰 저장·승인 처리가 그사이 바뀐 비밀번호를 옛 값으로 덮어쓰지 않게
@DynamicUpdate
@Entity
@Table(name="users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    private String password;

    @Column(name = "refresh_token_hash", length = 64)
    private String refreshTokenHash;

    @Column(name = "refresh_token_expires_at")
    private java.time.Instant refreshTokenExpiresAt;

    // 비밀번호를 바꾼 때. 그 전에 받은 토큰으로는 휴대폰 알림을 등록할 수 없다 (PushService)
    @Column(name = "password_changed_at")
    private java.time.Instant passwordChangedAt;

    // 역할: 새 회원은 일반 회원(USER). 관리자는 DB 에서 직접 지정 (설명서 12장)
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private UserRole role = UserRole.USER;

    // 상태: 새 회원은 승인 대기(PENDING). 관리자가 승인해야 로그인 가능
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private UserStatus status = UserStatus.PENDING;

    // 가입 신청 시각 (관리자 화면에서 오래된 신청부터 보기 위해)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "user")
    private List<Post> posts = new ArrayList<>();

    protected User() {
    }

    // DB 에 처음 저장되기 직전에 자동 실행
    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public void approve() {
        this.status = UserStatus.APPROVED;
    }

    public void reject() {
        this.status = UserStatus.REJECTED;
    }

    public java.time.Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public void changePassword(String encoded) {
        this.password = encoded;
        this.passwordChangedAt = java.time.Instant.now();
    }

    public UserRole getRole() {
        return role;
    }

    public UserStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public User(String name, String email, String password) {
        this.name = name;
        this.email = email;
        this.password = password;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }

    public String getRefreshTokenHash() { return refreshTokenHash; }
    public java.time.Instant getRefreshTokenExpiresAt() { return refreshTokenExpiresAt; }
    public void setRefreshToken(String hash, java.time.Instant expiresAt) {
        this.refreshTokenHash = hash;
        this.refreshTokenExpiresAt = expiresAt;
    }

    public List<Post> getPosts() {
        return posts;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
