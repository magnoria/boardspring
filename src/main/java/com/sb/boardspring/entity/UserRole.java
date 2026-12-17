package com.sb.boardspring.entity;

// 회원 역할: 일반 회원 / 관리자 (관리자만 /api/admin/** 사용 가능)
public enum UserRole {
    USER,
    ADMIN
}
