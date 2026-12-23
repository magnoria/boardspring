package com.sb.boardspring.dto;

// parentId: 답글을 달 댓글 (댓글이면 null)
public record CommentRequest(String content, Long parentId) {
    public CommentRequest(String content) {
        this(content, null);
    }
}
