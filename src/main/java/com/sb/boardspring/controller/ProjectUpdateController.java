package com.sb.boardspring.controller;

import com.sb.boardspring.entity.StudyNote;
import com.sb.boardspring.repository.StudyNoteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequiredArgsConstructor
public class ProjectUpdateController {
    private static final String PUBLIC_TAG = "프로젝트소개";
    private static final Pattern SUMMARY_HEADING = Pattern.compile("(?m)^#{1,6}\\s+프로젝트 소개 요약\\s*$");
    private static final Pattern NEXT_HEADING = Pattern.compile("(?m)^#{1,6}\\s+");
    private final StudyNoteRepository notes;

    public record Update(String title, String topic, String summary, Instant updatedAt) {}

    @GetMapping("/api/project-updates")
    @Transactional(readOnly = true)
    public ResponseEntity<List<Update>> list() {
        List<Update> updates = notes.findByTag(PUBLIC_TAG, PageRequest.of(0, 20)).stream()
                .map(note -> new Update(note.getTitle(), note.getTopic(), summary(note), note.getUpdatedAt()))
                .filter(update -> !update.summary().isBlank())
                .limit(6)
                .toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(updates);
    }

    static String summary(StudyNote note) {
        Matcher heading = SUMMARY_HEADING.matcher(note.getBody());
        if (!heading.find()) return "";
        String section = note.getBody().substring(heading.end());
        Matcher next = NEXT_HEADING.matcher(section);
        if (next.find()) section = section.substring(0, next.start());
        String text = section.replaceAll("(?s)```.*?```", " ")
                .replaceAll("(?m)^\\s*[-*]\\s+", "")
                .replaceAll("[`*_#]", "")
                .replaceAll("\\s+", " ").trim();
        return text.length() > 240 ? text.substring(0, 239) + "…" : text;
    }
}
