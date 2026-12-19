package com.sb.boardspring.controller;

import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.repository.MemberNoteRepository;
import com.sb.boardspring.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/me/notes")
@RequiredArgsConstructor
public class MemberNoteController {
    private final MemberNoteRepository notes;
    private final UserRepository users;

    public record Draft(@NotBlank @Size(max = 120) String title,
                        @NotBlank @Size(max = 60) String topic,
                        @NotBlank @Size(max = 50_000) String body,
                        @Size(max = 12) List<@NotBlank @Size(max = 40) String> tags) {}
    public record Summary(Long id, String title, String topic, Instant updatedAt, List<String> tags, boolean shared) {
        static Summary from(MemberNote n) { return new Summary(n.getId(), n.getTitle(), n.getTopic(), n.getUpdatedAt(), List.copyOf(n.getTags()), n.isShared()); }
    }
    public record Detail(Long id, String title, String topic, String body, Instant updatedAt, List<String> tags, boolean shared) {
        static Detail from(MemberNote n) { return new Detail(n.getId(), n.getTitle(), n.getTopic(), n.getBody(), n.getUpdatedAt(), List.copyOf(n.getTags()), n.isShared()); }
    }

    @GetMapping @Transactional(readOnly = true)
    public ResponseEntity<List<Summary>> list(@AuthenticationPrincipal Long userId) {
        requireUser(userId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(notes.findByUserIdOrderByUpdatedAtDesc(userId).stream().map(Summary::from).toList());
    }
    @GetMapping("/{id}") @Transactional(readOnly = true)
    public ResponseEntity<Detail> read(@PathVariable Long id, @AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Detail.from(mine(id, userId)));
    }
    @PostMapping
    public ResponseEntity<Detail> create(@Valid @RequestBody Draft draft, @AuthenticationPrincipal Long userId) {
        requireUser(userId);
        MemberNote note = notes.save(new MemberNote(users.getReferenceById(userId), draft.title(), draft.topic(), draft.body(), cleanTags(draft.tags())));
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(Detail.from(note));
    }
    @PutMapping("/{id}") @Transactional
    public ResponseEntity<Detail> update(@PathVariable Long id, @Valid @RequestBody Draft draft, @AuthenticationPrincipal Long userId) {
        MemberNote note = mine(id, userId);
        note.revise(draft.title(), draft.topic(), draft.body(), cleanTags(draft.tags()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Detail.from(note));
    }
    @DeleteMapping("/{id}") @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal Long userId) {
        notes.delete(mine(id, userId));
        return ResponseEntity.noContent().build();
    }
    @PutMapping("/{id}/sharing") @Transactional
    public ResponseEntity<Detail> share(@PathVariable Long id, @RequestBody Sharing sharing, @AuthenticationPrincipal Long userId) {
        MemberNote note = mine(id, userId);
        note.setShared(sharing.shared());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Detail.from(note));
    }
    public record Sharing(boolean shared) {}
    private MemberNote mine(Long id, Long userId) {
        requireUser(userId);
        return notes.findByIdAndUserId(id, userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    private void requireUser(Long userId) {
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    private List<String> cleanTags(List<String> tags) {
        return tags == null ? List.of() : tags.stream().map(String::strip).filter(tag -> !tag.isEmpty()).distinct().toList();
    }
}
