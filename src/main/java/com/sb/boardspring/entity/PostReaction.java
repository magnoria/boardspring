package com.sb.boardspring.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// 게시글 반응 — 한 사람은 글 하나에 반응 하나 (DB UNIQUE(post_id, user_id) 가 최종 보장)
@Entity
@Table(name = "post_reactions",
        uniqueConstraints = @UniqueConstraint(name = "uk_post_reactions_post_user", columnNames = {"post_id", "user_id"}))
public class PostReaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "post_id", nullable = false)
    private Post post;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ReactionType type;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected PostReaction() {
    }

    public PostReaction(Post post, User user, ReactionType type) {
        this.post = post;
        this.user = user;
        this.type = type;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    // 다른 반응으로 바꾸면 "방금 반응한 것" 으로 보고 시각도 새로 (인기글 7일 계산에 반영)
    public void change(ReactionType type) {
        this.type = type;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Post getPost() { return post; }
    public User getUser() { return user; }
    public ReactionType getType() { return type; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
