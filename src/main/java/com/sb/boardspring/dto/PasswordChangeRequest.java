package com.sb.boardspring.dto;

public record PasswordChangeRequest(String currentPassword, String newPassword) {
    // 기록에 비밀번호가 찍히지 않게
    @Override
    public String toString() { return "PasswordChangeRequest[***]"; }
}
