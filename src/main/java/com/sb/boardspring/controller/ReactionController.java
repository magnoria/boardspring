package com.sb.boardspring.controller;

import com.sb.boardspring.dto.PopularPostResponse;
import com.sb.boardspring.dto.ReactionRequest;
import com.sb.boardspring.dto.ReactionSummary;
import com.sb.boardspring.service.ReactionService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// 보기: GET /api/posts/{postId}/reactions, GET /api/posts/popular (누구나 — GET /api/posts/** permitAll)
// 남기기·바꾸기·취소: 로그인 필요 (anyRequest().authenticated())
@RestController
public class ReactionController {

    private final ReactionService reactionService;

    public ReactionController(ReactionService reactionService) {
        this.reactionService = reactionService;
    }

    // 로그인했으면 토큰으로 내 반응(mine)도 함께
    @GetMapping("/api/posts/{postId}/reactions")
    public ReactionSummary summary(@PathVariable Long postId, @AuthenticationPrincipal Long userId) {
        return reactionService.summary(postId, userId);
    }

    @PutMapping("/api/posts/{postId}/reactions")
    public ReactionSummary react(@PathVariable Long postId, @RequestBody ReactionRequest request,
                                 @AuthenticationPrincipal Long userId) {
        return reactionService.react(postId, userId, request.type());
    }

    @DeleteMapping("/api/posts/{postId}/reactions")
    public ReactionSummary cancel(@PathVariable Long postId, @AuthenticationPrincipal Long userId) {
        return reactionService.cancel(postId, userId);
    }

    // /api/posts/{postId} 보다 글자가 정확히 맞는 이 주소가 먼저 잡힘
    @GetMapping("/api/posts/popular")
    public List<PopularPostResponse> popular(@RequestParam(defaultValue = "7") int days,
                                             @RequestParam(defaultValue = "5") int limit) {
        return reactionService.popular(days, limit);
    }
}
