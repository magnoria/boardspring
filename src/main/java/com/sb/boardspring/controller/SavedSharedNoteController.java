package com.sb.boardspring.controller;

import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.SavedSharedNote;
import com.sb.boardspring.repository.MemberNoteRepository;
import com.sb.boardspring.repository.SavedSharedNoteRepository;
import com.sb.boardspring.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/api/me/saved-notes")
@RequiredArgsConstructor
public class SavedSharedNoteController {
    private final SavedSharedNoteRepository savedNotes;
    private final MemberNoteRepository notes;
    private final UserRepository users;

    @GetMapping @Transactional(readOnly = true)
    public ResponseEntity<List<SharedNoteController.Summary>> list(@AuthenticationPrincipal Long userId,
            @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String tag) {
        requireUser(userId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(savedNotes.findVisibleByUserId(userId).stream().map(SavedSharedNote::getNote)
                        .filter(note -> NoteSearch.matches(note, q, tag, note.getUser().getName()))
                        .map(SharedNoteController.Summary::from).toList());
    }

    @GetMapping("/{noteId}") @Transactional(readOnly = true)
    public ResponseEntity<Boolean> isSaved(@PathVariable Long noteId, @AuthenticationPrincipal Long userId) {
        requireUser(userId);
        sharedNote(noteId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(savedNotes.existsByNoteIdAndUserId(noteId, userId));
    }

    @PutMapping("/{noteId}") @Transactional
    public ResponseEntity<Void> save(@PathVariable Long noteId, @AuthenticationPrincipal Long userId) {
        requireUser(userId);
        MemberNote note = sharedNote(noteId);
        if (!savedNotes.existsByNoteIdAndUserId(noteId, userId))
            savedNotes.save(new SavedSharedNote(note, users.getReferenceById(userId)));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{noteId}") @Transactional
    public ResponseEntity<Void> remove(@PathVariable Long noteId, @AuthenticationPrincipal Long userId) {
        requireUser(userId);
        savedNotes.deleteByNoteIdAndUserId(noteId, userId);
        return ResponseEntity.noContent().build();
    }

    private MemberNote sharedNote(Long noteId) {
        return notes.findByIdAndSharedTrue(noteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private void requireUser(Long userId) {
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
}
