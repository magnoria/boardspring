package com.sb.boardspring.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// 일정 사진 — 내용은 디스크(files.dir/meetups)에, 여기에는 정보만
@Entity
@Table(name = "meetup_photos", indexes = @Index(name = "idx_meetup_photos_meetup", columnList = "meetup_id, id"))
public class MeetupPhoto {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meetup_id", nullable = false)
    private Meetup meetup;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploader_id", nullable = false)
    private User uploader;

    @Column(name = "stored_name", nullable = false, unique = true, length = 36)
    private String storedName;

    @Column(name = "content_type", nullable = false, length = 30)
    private String contentType;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected MeetupPhoto() {}

    public MeetupPhoto(Meetup meetup, User uploader, String storedName, String contentType) {
        this.meetup = meetup;
        this.uploader = uploader;
        this.storedName = storedName;
        this.contentType = contentType;
    }

    @PrePersist
    void onCreate() { createdAt = LocalDateTime.now(); }

    public Long getId() { return id; }
    public User getUploader() { return uploader; }
    public String getStoredName() { return storedName; }
    public String getContentType() { return contentType; }
}
