package com.sb.boardspring;

import com.sb.boardspring.entity.StudyNote;
import com.sb.boardspring.repository.StudyNoteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class StudyNoteRepositoryTests {
    @Autowired StudyNoteRepository notes;

    @Test
    void searchesBodyAndTagsAndKeepsOlderNotesWithoutTags() {
        StudyNote first = new StudyNote("첫 노트", "Java", "트랜잭션 격리 수준");
        first.setTags(List.of("데이터베이스", "시험"));
        notes.save(first);
        notes.save(new StudyNote("기존 노트", "기타", "메모"));
        notes.flush();

        assertThat(notes.search("격리", "%격리%")).extracting(StudyNote::getTitle).containsExactly("첫 노트");
        assertThat(notes.search("시험", "%시험%")).extracting(StudyNote::getTitle).containsExactly("첫 노트");
        assertThat(notes.search("", "%%")).hasSize(2);
        assertThat(notes.findByTag("프로젝트소개", PageRequest.of(0, 6))).isEmpty();
    }
}
