package com.sb.boardspring.controller;

import com.sb.boardspring.dto.CommentRequest;
import com.sb.boardspring.dto.CommentResponse;
import com.sb.boardspring.service.CommentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// 읽기: GET /api/posts/{postId}/comments (누구나)
// 쓰기·수정·삭제: 로그인 필요 (SecurityConfig 의 anyRequest().authenticated())
@RestController
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @GetMapping("/api/posts/{postId}/comments")
    public List<CommentResponse> list(@PathVariable Long postId) {
        return commentService.list(postId);
    }

    @PostMapping("/api/posts/{postId}/comments")
    public ResponseEntity<CommentResponse> create(@PathVariable Long postId, @RequestBody CommentRequest request,
                                                  @AuthenticationPrincipal Long userId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(commentService.create(postId, request, userId));
    }

    @PutMapping("/api/comments/{commentId}")
    public CommentResponse update(@PathVariable Long commentId, @RequestBody CommentRequest request,
                                  @AuthenticationPrincipal Long userId) {
        return commentService.update(commentId, request, userId);
    }

    // 관리자 여부는 토큰에서 온 권한(ROLE_ADMIN)으로 판단 — 화면에서 보낸 값은 믿지 않음
    @DeleteMapping("/api/comments/{commentId}")
    public ResponseEntity<Void> delete(@PathVariable Long commentId, Authentication auth) {
        boolean isAdmin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        commentService.delete(commentId, (Long) auth.getPrincipal(), isAdmin);
        return ResponseEntity.noContent().build();
    }
}
