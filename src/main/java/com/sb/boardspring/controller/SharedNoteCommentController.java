package com.sb.boardspring.controller;

import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.MemberNoteComment;
import com.sb.boardspring.repository.MemberNoteCommentRepository;
import com.sb.boardspring.repository.MemberNoteRepository;
import com.sb.boardspring.repository.UserRepository;
import com.sb.boardspring.service.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/shared-notes/{noteId}/comments")
@RequiredArgsConstructor
public class SharedNoteCommentController {
    private final MemberNoteRepository notes;
    private final MemberNoteCommentRepository comments;
    private final UserRepository users;
    private final NotificationService notifications;

    public record Draft(@NotBlank(message = "댓글 내용을 입력하세요.") @Size(max = 1000, message = "댓글은 1000자까지 쓸 수 있습니다.") String content) {}
    public record Detail(Long id, Long authorId, String author, String content, Instant createdAt) {
        static Detail from(MemberNoteComment comment) {
            return new Detail(comment.getId(), comment.getAuthor().getId(), comment.getAuthor().getName(),
                    comment.getContent(), comment.getCreatedAt());
        }
    }

    @GetMapping @Transactional(readOnly = true)
    public ResponseEntity<List<Detail>> list(@PathVariable Long noteId) {
        sharedNote(noteId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(comments.findByNoteIdWithAuthor(noteId).stream().map(Detail::from).toList());
    }

    @PostMapping @Transactional
    public ResponseEntity<Detail> create(@PathVariable Long noteId, @Valid @RequestBody Draft draft,
                                         @AuthenticationPrincipal Long userId) {
        MemberNote note = sharedNote(noteId);
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var actor = users.getReferenceById(userId);
        MemberNoteComment saved = comments.save(new MemberNoteComment(note, actor, draft.content()));
        notifications.sharedNoteComment(note, saved.getId(), actor);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(Detail.from(saved));
    }

    @DeleteMapping("/{commentId}") @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long noteId, @PathVariable Long commentId, Authentication auth) {
        sharedNote(noteId);
        MemberNoteComment comment = comments.findByIdAndNoteId(commentId, noteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Long userId = (Long) auth.getPrincipal();
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (!comment.getAuthor().getId().equals(userId) && !admin)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "본인 댓글만 삭제할 수 있습니다.");
        comments.delete(comment);
        notifications.sharedNoteCommentDeleted(commentId);
        return ResponseEntity.noContent().build();
    }

    private MemberNote sharedNote(Long noteId) {
        return notes.findByIdAndSharedTrue(noteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
