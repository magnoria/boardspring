package com.sb.boardspring.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// 한 줄 후기 — 한 사람은 일정 하나에 후기 하나
@Entity
@Table(name = "meetup_reviews", uniqueConstraints =
        @UniqueConstraint(name = "uk_meetup_reviews_meetup_user", columnNames = {"meetup_id", "user_id"}))
public class MeetupReview {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meetup_id", nullable = false)
    private Meetup meetup;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 300)
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected MeetupReview() {}

    public MeetupReview(Meetup meetup, User user, String content) {
        this.meetup = meetup;
        this.user = user;
        this.content = content;
    }

    @PrePersist
    void onCreate() { createdAt = LocalDateTime.now(); }

    public void setContent(String content) { this.content = content; }

    public User getUser() { return user; }
    public String getContent() { return content; }
}
