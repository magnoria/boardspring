package com.sb.boardspring.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import java.time.Instant;

// 알림을 받기로 한 기기(브라우저) 하나. endpoint 는 그 기기로 보내는 주소라서 로그나 화면에 내보내지 않는다
@Entity
@Table(name = "push_subscriptions",
        uniqueConstraints = @UniqueConstraint(name = "uk_push_subscriptions_endpoint", columnNames = "endpoint"),
        indexes = @Index(name = "idx_push_subscriptions_user", columnList = "user_id, id"))
public class PushSubscription {
    public static final int ENDPOINT_MAX = 700;

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false, length = ENDPOINT_MAX)
    private String endpoint;

    // 이 기기만 풀 수 있게 내용을 암호화할 때 쓰는 값
    @Column(nullable = false, length = 100)
    private String p256dh;

    @Column(nullable = false, length = 40)
    private String auth;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PushSubscription() {}

    public PushSubscription(User user, String endpoint, String p256dh, String auth) {
        this.endpoint = endpoint;
        update(user, p256dh, auth);
    }

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public void update(User user, String p256dh, String auth) {
        this.user = user;
        this.p256dh = p256dh;
        this.auth = auth;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getEndpoint() { return endpoint; }
    public String getP256dh() { return p256dh; }
    public String getAuth() { return auth; }
}
