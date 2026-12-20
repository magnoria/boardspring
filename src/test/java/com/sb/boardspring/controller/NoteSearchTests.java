package com.sb.boardspring.controller;

import com.sb.boardspring.entity.MemberNote;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class NoteSearchTests {
    private final MemberNote note = new MemberNote(null, "스프링 정리", "Java", "트랜잭션 전파를 배웠다", List.of("백엔드", "DB"));

    @Test
    void searchesBodyAndCombinesExactTagFilter() {
        assertTrue(NoteSearch.matches(note, " 트랜잭션 ", "db", null));
        assertFalse(NoteSearch.matches(note, "트랜잭션", "프론트엔드", null));
        assertFalse(NoteSearch.matches(note, "트랜잭션", "D", null));
    }

    @Test
    void sharedNotesCanAlsoMatchAuthor() {
        assertTrue(NoteSearch.matches(note, "작성자", "", "노트 작성자"));
        assertFalse(NoteSearch.matches(note, "작성자", "", null));
    }
}
