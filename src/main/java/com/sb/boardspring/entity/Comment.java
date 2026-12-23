package com.sb.boardspring.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.LocalDateTime;

// 게시글 댓글 — 읽기는 누구나, 쓰기는 로그인한 회원, 수정은 본인, 삭제는 본인 또는 관리자
@Entity
@Table(name = "comments")
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "post_id", nullable = false)
    private Post post;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    // 답글이면 맨 위 댓글, 댓글이면 null (답글의 답글도 맨 위 댓글에 붙여 한 단계로만 보인다)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id", updatable = false)
    private Comment parent;

    // 답글이 달린 댓글을 지우면 줄은 남기고 내용만 비운다 → 다른 사람의 답글이 함께 사라지지 않게
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean deleted;

    @Column(nullable = false, length = 1000)
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Comment() {
    }

    public Comment(Post post, User user, String content) {
        this(post, user, content, null);
    }

    public Comment(Post post, User user, String content, Comment parent) {
        this.post = post;
        this.user = user;
        this.parent = parent;
        this.content = content;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public void edit(String content) {
        this.content = content;
    }

    public void hide() {
        deleted = true;
        content = "";
    }

    public Long getId() { return id; }
    public Post getPost() { return post; }
    public User getUser() { return user; }
    public Comment getParent() { return parent; }
    public boolean isDeleted() { return deleted; }
    public String getContent() { return content; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
