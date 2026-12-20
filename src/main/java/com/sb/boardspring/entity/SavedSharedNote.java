package com.sb.boardspring.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import java.time.Instant;

@Entity
@Table(name = "saved_shared_notes", uniqueConstraints = @UniqueConstraint(name = "uk_saved_shared_notes_note_user", columnNames = {"note_id", "user_id"}))
public class SavedSharedNote {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "note_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private MemberNote note;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "saved_at", nullable = false, updatable = false)
    private Instant savedAt;

    protected SavedSharedNote() {}

    public SavedSharedNote(MemberNote note, User user) {
        this.note = note;
        this.user = user;
    }

    @PrePersist
    void onCreate() { savedAt = Instant.now(); }

    public MemberNote getNote() { return note; }
    public Instant getSavedAt() { return savedAt; }
}
