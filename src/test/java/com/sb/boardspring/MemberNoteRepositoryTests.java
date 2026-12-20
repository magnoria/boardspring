package com.sb.boardspring;

import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.LearningStatus;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.MemberNoteRepository;
import com.sb.boardspring.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class MemberNoteRepositoryTests {
    @Autowired MemberNoteRepository notes;
    @Autowired UserRepository users;

    @Test
    void onlyOwnerCanFindNote() {
        User owner = users.save(new User("회원1", "member-one@example.test", "unused"));
        User other = users.save(new User("회원2", "member-two@example.test", "unused"));
        MemberNote note = notes.save(new MemberNote(owner, "개인 노트", "Java", "비공개 내용", List.of("복습")));
        notes.flush();
        assertThat(note.getLearningStatus()).isEqualTo(LearningStatus.IN_PROGRESS);
        assertThat(notes.findByUserIdOrderByUpdatedAtDesc(owner.getId())).hasSize(1);
        assertThat(notes.findByUserIdOrderByUpdatedAtDesc(other.getId())).isEmpty();
        assertThat(notes.findByIdAndUserId(note.getId(), other.getId())).isEmpty();
        assertThat(notes.findBySharedTrueOrderByUpdatedAtDesc()).isEmpty();
        note.setShared(true);
        notes.flush();
        assertThat(notes.findBySharedTrueOrderByUpdatedAtDesc()).hasSize(1);
        assertThat(notes.findByIdAndSharedTrue(note.getId())).isPresent();
        note.setShared(false);
        notes.flush();
        assertThat(notes.findByIdAndSharedTrue(note.getId())).isEmpty();
        note.setLearningStatus(LearningStatus.REVIEWING);
        notes.flush();
        assertThat(notes.findByIdAndUserId(note.getId(), owner.getId()).orElseThrow().getLearningStatus())
                .isEqualTo(LearningStatus.REVIEWING);
    }
}
