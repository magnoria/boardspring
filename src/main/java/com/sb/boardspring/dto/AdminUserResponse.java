package com.sb.boardspring.dto;

import com.sb.boardspring.entity.User;

import java.time.LocalDateTime;

// 관리자 화면에 보여 줄 회원 정보 (비밀번호는 절대 넣지 않음)
public class AdminUserResponse {

    private Long id;
    private String name;
    private String email;
    private String role;
    private String status;
    private LocalDateTime createdAt;

    public AdminUserResponse(User user) {
        this.id = user.getId();
        this.name = user.getName();
        this.email = user.getEmail();
        this.role = user.getRole() == null ? null : user.getRole().name();
        this.status = user.getStatus() == null ? null : user.getStatus().name();
        this.createdAt = user.getCreatedAt();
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

    public String getRole() {
        return role;
    }

    public String getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
