package com.sb.boardspring.dto;

import com.sb.boardspring.entity.AdminFile;

import java.time.LocalDateTime;

// 디스크 저장 이름(storedName)은 밖으로 내보내지 않음
public record AdminFileResponse(
        Long id,
        String name,
        String contentType,
        long size,
        String memo,
        String uploaderName,
        LocalDateTime createdAt
) {
    public static AdminFileResponse from(AdminFile f) {
        return new AdminFileResponse(f.getId(), f.getOriginalName(), f.getContentType(), f.getSize(),
                f.getMemo(), f.getUploader().getName(), f.getCreatedAt());
    }
}
