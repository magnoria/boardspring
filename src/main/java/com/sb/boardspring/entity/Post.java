package com.sb.boardspring.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.LocalDateTime;

@Entity
@Table(name = "posts")
public class Post {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    private String title;

    @Column(columnDefinition = "TEXT")
    private String content;

    @ManyToOne(fetch = FetchType.LAZY)// 필요할때만 조회
    @JoinColumn(name = "user_id", nullable = false) // 여기 join부분이 라라벨과 조금 다름  관계선언이 라라벨이 더 짧고 직관적 java는 명시적
    private User user;

    // 이 열이 생기기 전에 쓴 글은 비어 있을 수 있다
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    // 조회수는 PostRepository.addView 로만 올린다. updatable=false: 글을 수정해 저장할 때 그사이 오른 수를 되돌리지 않게
    @ColumnDefault("0")
    @Column(name = "view_count", nullable = false, updatable = false)
    private long viewCount;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    protected Post() {
    }

    public Post(String title, String content, User user) {
        this.title = title;
        this.content = content;
        this.user = user;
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

    public User getUser() {
        return user;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public long getViewCount() {
        return viewCount;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public void setUser(User user) {
        this.user = user;
    }
}

