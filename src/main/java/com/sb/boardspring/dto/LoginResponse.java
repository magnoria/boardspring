package com.sb.boardspring.dto;

public class LoginResponse {

    private Long id;
    private String name;
    private String email;
    private String role;     // USER / ADMIN — 화면에서 관리자 메뉴를 보일지 정할 때 사용
    private String token;
    private String message;

    public LoginResponse(Long id, String name, String email, String role, String token, String message) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.role = role;
        this.token = token;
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

    public String getMessage() {
        return message;
    }

}
