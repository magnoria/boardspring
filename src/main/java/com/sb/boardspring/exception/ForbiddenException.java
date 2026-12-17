package com.sb.boardspring.exception;

// "누구인지는 알지만 허용할 수 없음" (HTTP 403) — 예: 승인 대기 중인 회원의 로그인
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
