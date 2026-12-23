package com.sb.boardspring.dto;

import com.sb.boardspring.entity.Comment;

import java.time.LocalDateTime;

// parentId: 답글이면 맨 위 댓글 id. deleted: 답글 때문에 자리만 남은 댓글 (쓴 사람과 내용은 보내지 않음)
public record CommentResponse(Long id, Long postId, Long userId, String userName, String content,
                              LocalDateTime createdAt, LocalDateTime updatedAt, Long parentId, boolean deleted) {

    public static CommentResponse from(Comment c) {
        Long parentId = c.getParent() == null ? null : c.getParent().getId();
        if (c.isDeleted()) {
            return new CommentResponse(c.getId(), c.getPost().getId(), null, null, null,
                    c.getCreatedAt(), null, parentId, true);
        }
        return new CommentResponse(c.getId(), c.getPost().getId(), c.getUser().getId(), c.getUser().getName(),
                c.getContent(), c.getCreatedAt(), c.getUpdatedAt(), parentId, false);
    }
}
