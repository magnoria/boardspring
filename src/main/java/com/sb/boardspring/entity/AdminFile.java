package com.sb.boardspring.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

// 관리자 전용 파일 — 파일 내용은 디스크(files.dir)에, 여기에는 정보만
@Entity
@Table(name = "admin_files")
public class AdminFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 올린 사람이 보던 원래 이름 (다운로드할 때 이 이름으로 내려줌)
    @Column(name = "original_name", nullable = false, length = 255)
    private String originalName;

    // 디스크에 저장한 이름 (UUID) — 사용자가 정한 이름을 경로에 절대 쓰지 않기 위해
    @Column(name = "stored_name", nullable = false, unique = true, length = 64)
    private String storedName;

    @Column(name = "content_type", length = 150)
    private String contentType;

    @Column(nullable = false)
    private long size;

    @Column(length = 500)
    private String memo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploader_id", nullable = false)
    private User uploader;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AdminFile() {
    }

    public AdminFile(String originalName, String storedName, String contentType, long size, String memo, User uploader) {
        this.originalName = originalName;
        this.storedName = storedName;
        this.contentType = contentType;
        this.size = size;
        this.memo = memo;
        this.uploader = uploader;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getOriginalName() { return originalName; }
    public String getStoredName() { return storedName; }
    public String getContentType() { return contentType; }
    public long getSize() { return size; }
    public String getMemo() { return memo; }
    public User getUploader() { return uploader; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
