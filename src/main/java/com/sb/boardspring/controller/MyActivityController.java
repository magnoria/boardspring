package com.sb.boardspring.controller;

import com.sb.boardspring.entity.PostBookmark;
import com.sb.boardspring.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MyActivityController {
    private final PostRepository posts;
    private final CommentRepository comments;
    private final PostReactionRepository reactions;
    private final PostBookmarkRepository bookmarks;
    private final UserRepository users;

    public record PostItem(Long id, String title) {}
    public record CommentItem(Long id, Long postId, String postTitle, String content, LocalDateTime createdAt) {}
    public record ReactionItem(Long postId, String postTitle, String type, LocalDateTime createdAt) {}
    public record BookmarkItem(Long postId, String title, LocalDateTime createdAt) {}
    public record Activity(List<PostItem> posts, List<CommentItem> comments, List<ReactionItem> reactions) {}

    @GetMapping("/activity")
    @Transactional(readOnly = true)
    public Activity activity(@AuthenticationPrincipal Long userId) {
        requireUser(userId);
        return new Activity(
                posts.findByUserIdOrderByIdDesc(userId).stream().map(p -> new PostItem(p.getId(), p.getTitle())).toList(),
                comments.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(userId).stream().map(c -> new CommentItem(c.getId(), c.getPost().getId(), c.getPost().getTitle(), c.getContent(), c.getCreatedAt())).toList(),
                reactions.findByUserIdOrderByCreatedAtDesc(userId).stream().map(r -> new ReactionItem(r.getPost().getId(), r.getPost().getTitle(), r.getType().name(), r.getCreatedAt())).toList());
    }

    @GetMapping("/bookmarks")
    @Transactional(readOnly = true)
    public List<BookmarkItem> bookmarks(@AuthenticationPrincipal Long userId) {
        requireUser(userId);
        return bookmarks.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(b -> new BookmarkItem(b.getPost().getId(), b.getPost().getTitle(), b.getCreatedAt())).toList();
    }

    @GetMapping("/bookmarks/{postId}")
    public boolean bookmarked(@PathVariable Long postId, @AuthenticationPrincipal Long userId) {
        requireUser(userId);
        return bookmarks.existsByPostIdAndUserId(postId, userId);
    }

    @PutMapping("/bookmarks/{postId}")
    @Transactional
    public ResponseEntity<Void> addBookmark(@PathVariable Long postId, @AuthenticationPrincipal Long userId) {
        requireUser(userId);
        if (!bookmarks.existsByPostIdAndUserId(postId, userId)) {
            var post = posts.findById(postId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            bookmarks.save(new PostBookmark(post, users.getReferenceById(userId)));
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/bookmarks/{postId}")
    @Transactional
    public ResponseEntity<Void> removeBookmark(@PathVariable Long postId, @AuthenticationPrincipal Long userId) {
        requireUser(userId);
        bookmarks.deleteByPostIdAndUserId(postId, userId);
        return ResponseEntity.noContent().build();
    }

    private void requireUser(Long userId) {
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
}
