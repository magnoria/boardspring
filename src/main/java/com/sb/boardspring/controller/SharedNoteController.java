package com.sb.boardspring.controller;

import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.LearningStatus;
import com.sb.boardspring.repository.MemberNoteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/shared-notes")
@RequiredArgsConstructor
public class SharedNoteController {
    private final MemberNoteRepository notes;
    public record Summary(Long id, String title, String topic, String author, Instant updatedAt, List<String> tags, LearningStatus learningStatus) {
        static Summary from(MemberNote n) { return new Summary(n.getId(), n.getTitle(), n.getTopic(), n.getUser().getName(), n.getUpdatedAt(), List.copyOf(n.getTags()), n.getLearningStatus()); }
    }
    public record Detail(Long id, String title, String topic, String author, String body, Instant updatedAt, List<String> tags, LearningStatus learningStatus) {
        static Detail from(MemberNote n) { return new Detail(n.getId(), n.getTitle(), n.getTopic(), n.getUser().getName(), n.getBody(), n.getUpdatedAt(), List.copyOf(n.getTags()), n.getLearningStatus()); }
    }
    @GetMapping @Transactional(readOnly = true)
    public ResponseEntity<List<Summary>> list(@RequestParam(defaultValue = "") String q,
                                              @RequestParam(defaultValue = "") String tag) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(notes.findBySharedTrueOrderByUpdatedAtDesc().stream()
                        .filter(note -> NoteSearch.matches(note, q, tag, note.getUser().getName()))
                        .map(Summary::from).toList());
    }
    @GetMapping("/{id}") @Transactional(readOnly = true)
    public ResponseEntity<Detail> read(@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Detail.from(notes.findByIdAndSharedTrue(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND))));
    }
}
