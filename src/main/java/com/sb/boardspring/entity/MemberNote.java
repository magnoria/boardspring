package com.sb.boardspring.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "member_notes")
public class MemberNote {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @Column(nullable = false, length = 120)
    private String title;
    @Column(nullable = false, length = 60)
    private String topic;
    @Column(nullable = false, columnDefinition = "text")
    private String body;
    @ElementCollection
    @CollectionTable(name = "member_note_tags", joinColumns = @JoinColumn(name = "note_id"))
    @Column(name = "tag", nullable = false, length = 40)
    private List<String> tags = new ArrayList<>();
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Column(nullable = false)
    private boolean shared = false;
    @Enumerated(EnumType.STRING)
    @Column(name = "learning_status", nullable = false, length = 20)
    private LearningStatus learningStatus = LearningStatus.IN_PROGRESS;

    protected MemberNote() {}
    public MemberNote(User user, String title, String topic, String body, List<String> tags) {
        this.user = user;
        revise(title, topic, body, tags);
    }
    public void revise(String title, String topic, String body, List<String> tags) {
        this.title = title.strip(); this.topic = topic.strip(); this.body = body;
        this.tags.clear(); if (tags != null) this.tags.addAll(tags);
        this.updatedAt = Instant.now();
    }
    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getTitle() { return title; }
    public String getTopic() { return topic; }
    public String getBody() { return body; }
    public List<String> getTags() { return tags; }
    public Instant getUpdatedAt() { return updatedAt; }
    public boolean isShared() { return shared; }
    public void setShared(boolean shared) { this.shared = shared; }
    public LearningStatus getLearningStatus() { return learningStatus; }
    public void setLearningStatus(LearningStatus learningStatus) {
        this.learningStatus = learningStatus;
        this.updatedAt = Instant.now();
    }
}
