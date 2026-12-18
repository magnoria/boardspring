package com.sb.boardspring.dto;

public record PopularPostResponse(Long id, String title, String userName, long reactionCount, long commentCount) {
}
