package com.sb.boardspring.controller;

import com.sb.boardspring.entity.MemberNote;
import java.util.Locale;

final class NoteSearch {
    private NoteSearch() {}

    static boolean matches(MemberNote note, String query, String tag, String author) {
        String selectedTag = normalize(tag);
        if (!selectedTag.isEmpty() && note.getTags().stream().noneMatch(value -> normalize(value).equals(selectedTag))) return false;

        String term = normalize(query);
        return term.isEmpty()
                || contains(note.getTitle(), term)
                || contains(note.getTopic(), term)
                || contains(note.getBody(), term)
                || contains(author, term)
                || note.getTags().stream().anyMatch(value -> contains(value, term));
    }

    private static boolean contains(String value, String term) {
        return normalize(value).contains(term);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }
}
