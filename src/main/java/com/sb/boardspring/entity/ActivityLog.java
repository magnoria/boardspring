package com.sb.boardspring.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// 활동 기록 — 회원 활동(USER)과 관리자 활동(ADMIN)을 한 표에 category 로 나눠 저장
// 기록은 고치지 않는다 (setter 없음). 오래된 기록은 ActivityLogService 가 정해진 기간 뒤 지움
@Entity
@Table(name = "activity_logs")
public class ActivityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10)
    private String category;

    @Column(nullable = false, length = 40)
    private String action;

    // users 와 FK 로 묶지 않음: 기록은 회원 정보와 상관없이 그대로 남아야 하므로 id·이름을 복사해 둠
    @Column(name = "actor_id")
    private Long actorId;

    @Column(name = "actor_name", length = 100)
    private String actorName;

    @Column(name = "target_type", length = 20)
    private String targetType;

    @Column(name = "target_id")
    private Long targetId;

    @Column(length = 500)
    private String detail;

    @Column(length = 64)
    private String ip;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ActivityLog() {
    }

    public ActivityLog(String category, String action, Long actorId, String actorName,
                       String targetType, Long targetId, String detail, String ip) {
        this.category = category;
        this.action = action;
        this.actorId = actorId;
        this.actorName = actorName;
        this.targetType = targetType;
        this.targetId = targetId;
        this.detail = detail;
        this.ip = ip;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getCategory() { return category; }
    public String getAction() { return action; }
    public Long getActorId() { return actorId; }
    public String getActorName() { return actorName; }
    public String getTargetType() { return targetType; }
    public Long getTargetId() { return targetId; }
    public String getDetail() { return detail; }
    public String getIp() { return ip; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
