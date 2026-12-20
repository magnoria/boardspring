package com.sb.boardspring;

import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.SavedSharedNote;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.MemberNoteRepository;
import com.sb.boardspring.repository.SavedSharedNoteRepository;
import com.sb.boardspring.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class SavedSharedNoteRepositoryTests {
    @Autowired UserRepository users;
    @Autowired MemberNoteRepository notes;
    @Autowired SavedSharedNoteRepository savedNotes;

    @Test
    void showsOnlySavedSharedNotesForTheOwner() {
        User owner = users.save(new User("작성자", "saved-owner@example.test", "unused"));
        User reader = users.save(new User("독자", "saved-reader@example.test", "unused"));
        User other = users.save(new User("다른 회원", "saved-other@example.test", "unused"));
        MemberNote note = notes.save(new MemberNote(owner, "공유 노트", "Java", "본문", List.of("복습")));
        note.setShared(true);
        notes.flush();
        savedNotes.save(new SavedSharedNote(note, reader));
        savedNotes.flush();

        assertThat(savedNotes.findVisibleByUserId(reader.getId())).hasSize(1);
        assertThat(savedNotes.findVisibleByUserId(other.getId())).isEmpty();
        note.setShared(false);
        notes.flush();
        assertThat(savedNotes.findVisibleByUserId(reader.getId())).isEmpty();
        assertThat(savedNotes.existsByNoteIdAndUserId(note.getId(), reader.getId())).isTrue();
        note.setShared(true);
        notes.flush();
        assertThat(savedNotes.findVisibleByUserId(reader.getId())).hasSize(1);
    }
}
