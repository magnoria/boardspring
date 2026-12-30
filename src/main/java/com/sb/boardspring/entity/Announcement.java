package com.sb.boardspring.entity;

import jakarta.persistence.*;
import java.time.Instant;

// 관리자가 직접 보낸 알림의 기록. 회원에게 간 알림은 notifications 에 한 줄씩 따로 저장된다
@Entity
@Table(name = "announcements")
public class Announcement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sender_name", nullable = false, length = 255)
    private String senderName;

    @Column(nullable = false, length = 40)
    private String title;

    @Column(nullable = false, length = 150)
    private String body;

    @Column(name = "recipient_count", nullable = false)
    private int recipientCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Announcement() {}

    public Announcement(String senderName, String title, String body, int recipientCount) {
        this.senderName = senderName;
        this.title = title;
        this.body = body;
        this.recipientCount = recipientCount;
    }

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public Long getId() { return id; }
    public String getSenderName() { return senderName; }
    public String getTitle() { return title; }
    public String getBody() { return body; }
    public int getRecipientCount() { return recipientCount; }
    public Instant getCreatedAt() { return createdAt; }
}
