package com.sb.boardspring.dto;

import com.sb.boardspring.entity.ActivityLog;

import java.time.LocalDateTime;

public record ActivityLogResponse(Long id, String category, String action, Long actorId, String actorName,
                                  String targetType, Long targetId, String detail, String ip,
                                  LocalDateTime createdAt) {

    public static ActivityLogResponse from(ActivityLog a) {
        return new ActivityLogResponse(a.getId(), a.getCategory(), a.getAction(), a.getActorId(), a.getActorName(),
                a.getTargetType(), a.getTargetId(), a.getDetail(), a.getIp(), a.getCreatedAt());
    }
}
