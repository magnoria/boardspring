package com.sb.boardspring.dto;

import com.sb.boardspring.entity.Comment;

import java.time.LocalDateTime;

public record CommentResponse(Long id, Long postId, Long userId, String userName, String content,
                              LocalDateTime createdAt, LocalDateTime updatedAt) {

    public static CommentResponse from(Comment c) {
        return new CommentResponse(c.getId(), c.getPost().getId(), c.getUser().getId(), c.getUser().getName(),
                c.getContent(), c.getCreatedAt(), c.getUpdatedAt());
    }
}
