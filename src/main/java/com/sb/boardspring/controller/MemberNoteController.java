package com.sb.boardspring.controller;

import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.LearningStatus;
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

    public record Draft(@NotBlank(message = "제목을 입력하세요.") @Size(max = 120, message = "제목은 120자까지 쓸 수 있습니다.") String title,
                        @NotBlank(message = "주제를 입력하세요.") @Size(max = 60, message = "주제는 60자까지 쓸 수 있습니다.") String topic,
                        @NotBlank(message = "내용을 입력하세요.") @Size(max = 50_000, message = "내용은 5만 자까지 쓸 수 있습니다.") String body,
                        @Size(max = 12, message = "태그는 12개까지 넣을 수 있습니다.")
            List<@NotBlank(message = "빈 태그는 넣을 수 없습니다.") @Size(max = 40, message = "태그 하나는 40자까지 쓸 수 있습니다.") String> tags,
                        LearningStatus learningStatus) {}
    public record Summary(Long id, String title, String topic, Instant updatedAt, List<String> tags, boolean shared, LearningStatus learningStatus, String blockReason) {
        static Summary from(MemberNote n) { return new Summary(n.getId(), n.getTitle(), n.getTopic(), n.getUpdatedAt(), List.copyOf(n.getTags()), n.isShared(), n.getLearningStatus(), n.getBlockReason()); }
    }
    public record Detail(Long id, String title, String topic, String body, Instant updatedAt, List<String> tags, boolean shared, LearningStatus learningStatus, String blockReason) {
        static Detail from(MemberNote n) { return new Detail(n.getId(), n.getTitle(), n.getTopic(), n.getBody(), n.getUpdatedAt(), List.copyOf(n.getTags()), n.isShared(), n.getLearningStatus(), n.getBlockReason()); }
    }

    @GetMapping @Transactional(readOnly = true)
    public ResponseEntity<List<Summary>> list(@AuthenticationPrincipal Long userId,
                                              @RequestParam(defaultValue = "") String q,
                                              @RequestParam(defaultValue = "") String tag) {
        requireUser(userId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(notes.findByUserIdOrderByUpdatedAtDesc(userId).stream()
                        .filter(note -> NoteSearch.matches(note, q, tag, null))
                        .map(Summary::from).toList());
    }
    @GetMapping("/{id}") @Transactional(readOnly = true)
    public ResponseEntity<Detail> read(@PathVariable Long id, @AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Detail.from(mine(id, userId)));
    }
    @PostMapping
    public ResponseEntity<Detail> create(@Valid @RequestBody Draft draft, @AuthenticationPrincipal Long userId) {
        requireUser(userId);
        MemberNote note = new MemberNote(users.getReferenceById(userId), draft.title(), draft.topic(), draft.body(), cleanTags(draft.tags()));
        if (draft.learningStatus() != null) note.setLearningStatus(draft.learningStatus());
        note = notes.save(note);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(Detail.from(note));
    }
    @PutMapping("/{id}") @Transactional
    public ResponseEntity<Detail> update(@PathVariable Long id, @Valid @RequestBody Draft draft, @AuthenticationPrincipal Long userId) {
        MemberNote note = mine(id, userId);
        note.revise(draft.title(), draft.topic(), draft.body(), cleanTags(draft.tags()));
        if (draft.learningStatus() != null) note.setLearningStatus(draft.learningStatus());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Detail.from(note));
    }
    @DeleteMapping("/{id}") @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal Long userId) {
        notes.delete(mine(id, userId));
        return ResponseEntity.noContent().build();
    }
    @PutMapping("/{id}/sharing") @Transactional
    public ResponseEntity<Detail> share(@PathVariable Long id, @RequestBody Sharing sharing, @AuthenticationPrincipal Long userId) {
        requireUser(userId);
        MemberNote note = notes.findLockedById(id).filter(n -> n.getUser().getId().equals(userId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (sharing.shared() && note.isBlocked())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "관리자가 내린 노트라서 공유할 수 없습니다. 이유: " + note.getBlockReason());
        note.setShared(sharing.shared());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Detail.from(note));
    }
    public record Sharing(boolean shared) {}
    public record StatusChange(@jakarta.validation.constraints.NotNull LearningStatus learningStatus) {}
    @PutMapping("/{id}/status") @Transactional
    public ResponseEntity<Detail> changeStatus(@PathVariable Long id, @Valid @RequestBody StatusChange change,
                                               @AuthenticationPrincipal Long userId) {
        MemberNote note = mine(id, userId);
        note.setLearningStatus(change.learningStatus());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Detail.from(note));
    }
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
