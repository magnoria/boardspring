package com.sb.boardspring.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

public class LoginResponse {

    private Long id;
    private String name;
    private String email;
    private String role;     // USER / ADMIN — 화면에서 관리자 메뉴를 보일지 정할 때 사용
    private String token;
    private String refreshToken;
    private String message;

    public LoginResponse(Long id, String name, String email, String role, String token, String refreshToken, String message) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.role = role;
        this.token = token;
        this.refreshToken = refreshToken;
        this.message = message;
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

    public String getToken() {
        return token;
    }
    // 리프레시 토큰은 httpOnly 쿠키로만 보낸다 (본문 JSON 에 넣으면 자바스크립트가 읽을 수 있음)
    @JsonIgnore
    public String getRefreshToken() { return refreshToken; }

    public String getMessage() {
        return message;
    }

}
