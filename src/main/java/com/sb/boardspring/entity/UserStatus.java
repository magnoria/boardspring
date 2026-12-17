package com.sb.boardspring.entity;

// 회원 상태: 가입하면 PENDING → 관리자가 APPROVED(승인) 또는 REJECTED(거절)
public enum UserStatus {
    PENDING,
    APPROVED,
    REJECTED
}
