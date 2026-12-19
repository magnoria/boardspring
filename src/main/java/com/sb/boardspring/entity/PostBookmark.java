package com.sb.boardspring.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "post_bookmarks", uniqueConstraints = @UniqueConstraint(name = "uk_post_bookmarks_post_user", columnNames = {"post_id", "user_id"}))
public class PostBookmark {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "post_id", nullable = false)
    private Post post;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected PostBookmark() {}
    public PostBookmark(Post post, User user) { this.post = post; this.user = user; }
    @PrePersist void onCreate() { createdAt = LocalDateTime.now(); }
    public Post getPost() { return post; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
