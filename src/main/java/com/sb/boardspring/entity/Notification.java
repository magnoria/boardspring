package com.sb.boardspring.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import java.time.Instant;

@Entity
@Table(name = "notifications",
        uniqueConstraints = @UniqueConstraint(name = "uk_notifications_type_source_recipient",
                columnNames = {"type", "source_id", "recipient_id"}),
        indexes = {
                @Index(name = "idx_notifications_recipient_id", columnList = "recipient_id, id"),
                @Index(name = "idx_notifications_recipient_read", columnList = "recipient_id, read_at")
        })
public class Notification {
    private static final int DETAIL_MAX = 200;

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationType type;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "actor_name", nullable = false, length = 255)
    private String actorName;

    // 글·노트·일정 제목 (알림을 만든 때의 내용)
    @Column(length = DETAIL_MAX)
    private String detail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "read_at")
    private Instant readAt;

    protected Notification() {}

    public Notification(User recipient, NotificationType type, Long sourceId, Long targetId, String actorName, String detail) {
        this.recipient = recipient;
        this.type = type;
        this.sourceId = sourceId;
        this.targetId = targetId;
        this.actorName = actorName;
        this.detail = detail == null || detail.length() <= DETAIL_MAX ? detail : detail.substring(0, DETAIL_MAX - 1) + "…";
    }

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public void markRead() {
        if (readAt == null) readAt = Instant.now();
    }

    public Long getId() { return id; }
    public User getRecipient() { return recipient; }
    public NotificationType getType() { return type; }
    public Long getSourceId() { return sourceId; }
    public Long getTargetId() { return targetId; }
    public String getActorName() { return actorName; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
}
