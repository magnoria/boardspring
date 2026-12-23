package com.sb.boardspring.entity;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

// 회원끼리 정한 일정. 날짜가 지나면 "기록"이 된다.
// 기록 여부는 저장하지 않고 날짜로 계산한다 → 서버가 꺼져 있던 날이 있어도 틀리지 않음
@Entity
@Table(name = "meetups", indexes = @Index(name = "idx_meetups_starts_at", columnList = "starts_at"))
public class Meetup {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "creator_id", nullable = false)
    private User creator;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, length = 200)
    private String place;

    @Column(length = 2000)
    private String description;

    // 한국 시간 기준 날짜와 시각
    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Meetup() {}

    public Meetup(User creator, String title, String place, String description, LocalDateTime startsAt) {
        this.creator = creator;
        revise(title, place, description, startsAt);
    }

    @PrePersist
    void onCreate() { createdAt = LocalDateTime.now(); }

    public void revise(String title, String place, String description, LocalDateTime startsAt) {
        this.title = title;
        this.place = place;
        this.description = description;
        this.startsAt = startsAt;
    }

    // 정한 날짜가 지났는지 (당일은 아직 일정, 다음 날 0시부터 기록)
    public boolean isPast(LocalDate today) { return startsAt.toLocalDate().isBefore(today); }

    public boolean isStarted(LocalDateTime now) { return !startsAt.isAfter(now); }

    public Long getId() { return id; }
    public User getCreator() { return creator; }
    public String getTitle() { return title; }
    public String getPlace() { return place; }
    public String getDescription() { return description; }
    public LocalDateTime getStartsAt() { return startsAt; }
}
