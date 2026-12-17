package com.sb.boardspring.dto;

public class SignupResponse {

    private Long id;
    private String name;
    private String email;
    private String status;   // 가입 직후에는 항상 PENDING
    private String message;

    public SignupResponse(Long id, String name, String email, String status, String message) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.status = status;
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

    public String getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }
}
