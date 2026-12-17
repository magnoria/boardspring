package com.sb.boardspring.dto;

import com.sb.boardspring.entity.Notice;

import java.time.LocalDateTime;

public record NoticeResponse(
        Long id,
        String title,
        String content,
        String authorName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static NoticeResponse from(Notice n) {
        return new NoticeResponse(n.getId(), n.getTitle(), n.getContent(),
                n.getAuthor().getName(), n.getCreatedAt(), n.getUpdatedAt());
    }
}
