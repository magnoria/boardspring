package com.sb.boardspring.dto;

// 공지 작성·수정 요청 { "title": "...", "content": "..." }
public record NoticeRequest(String title, String content) {
}
