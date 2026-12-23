package com.sb.boardspring.dto;

import com.sb.boardspring.entity.Post;
import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public class PostResponse {

    private Long id;
    private String title;
    private String content;
    private Long userId;
    private String userName;
    private long commentCount;
    private long reactionCount;
    private LocalDateTime createdAt;
    private long viewCount;

    public PostResponse(Long id, String title, String content, Long userId, String userName, long commentCount, long reactionCount,
                        LocalDateTime createdAt, long viewCount){
        this.id = id;
        this.title = title;
        this.content = content;
        this.userId = userId;
        this.userName = userName;
        this.commentCount = commentCount;
        this.reactionCount = reactionCount;
        this.createdAt = createdAt;
        this.viewCount = viewCount;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUserName() {
        return userName;
    }

    public long getCommentCount() {
        return commentCount;
    }

    public long getReactionCount() {
        return reactionCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public long getViewCount() {
        return viewCount;
    }

    public static PostResponse from(Post post, long commentCount, long reactionCount){
        return new PostResponse(post.getId(), post.getTitle(), post.getContent(),
                post.getUser().getId(), post.getUser().getName(), commentCount, reactionCount,
                post.getCreatedAt(), post.getViewCount());
    }

    public static PostResponse from(Post post){
        return PostResponse.builder()
                .id(post.getId())
                .title(post.getTitle())
                .content(post.getContent())
                .userId(post.getUser().getId())
                .userName(post.getUser().getName())
                .createdAt(post.getCreatedAt())
                .viewCount(post.getViewCount())
                .build();
    }

}
