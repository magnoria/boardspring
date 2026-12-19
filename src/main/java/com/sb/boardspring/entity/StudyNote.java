package com.sb.boardspring.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudyNote {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 60)
    private String topic;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    @ElementCollection
    @CollectionTable(name = "study_note_tags", joinColumns = @JoinColumn(name = "note_id"))
    @Column(name = "tag", nullable = false, length = 40)
    private List<String> tags = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "study_note_files", joinColumns = @JoinColumn(name = "note_id"),
            inverseJoinColumns = @JoinColumn(name = "file_id"))
    private List<AdminFile> files = new ArrayList<>();

    @Column(nullable = false)
    private Instant updatedAt;

    public StudyNote(String title, String topic, String body) {
        revise(title, topic, body);
    }

    public void revise(String title, String topic, String body) {
        this.title = title.strip();
        this.topic = topic.strip();
        this.body = body;
        this.updatedAt = Instant.now();
    }

    public void setTags(List<String> tags) {
        this.tags.clear();
        if (tags != null) this.tags.addAll(tags);
    }

    public void addFile(AdminFile file) {
        files.add(file);
    }

    public void removeFile(long fileId) {
        files.removeIf(file -> file.getId() == fileId);
    }
}
