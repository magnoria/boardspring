package com.sb.boardspring.service;

import com.sb.boardspring.dto.PopularPostResponse;
import com.sb.boardspring.dto.ReactionSummary;
import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.PostReaction;
import com.sb.boardspring.entity.ReactionType;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.CommentRepository;
import com.sb.boardspring.repository.PostReactionRepository;
import com.sb.boardspring.repository.PostRepository;
import com.sb.boardspring.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

// 게시글 반응(👍❤️😂😮😢)과 인기글
//  - 한 사람은 글 하나에 반응 하나. 다른 반응을 누르면 바꾸고, 같은 반응을 다시 누르면 화면이 DELETE 로 취소
//  - "하나만" 은 코드(먼저 찾아보기)와 DB UNIQUE(post_id, user_id) 두 겹으로 지킴
@Service
public class ReactionService {

    private final PostReactionRepository reactionRepository;
    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final CommentRepository commentRepository;
    private final TransactionTemplate tx;

    public ReactionService(PostReactionRepository reactionRepository, PostRepository postRepository,
                           UserRepository userRepository, CommentRepository commentRepository,
                           PlatformTransactionManager transactionManager) {
        this.reactionRepository = reactionRepository;
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.commentRepository = commentRepository;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Transactional(readOnly = true)
    public ReactionSummary summary(Long postId, Long userId) {
        if (!postRepository.existsById(postId)) {
            throw new IllegalArgumentException("해당 게시글이 존재하지 않습니다.");
        }
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ReactionType t : ReactionType.values()) {
            counts.put(t.name(), 0L);
        }
        long total = 0;
        for (Object[] row : reactionRepository.countByType(postId)) {
            long n = (Long) row[1];
            counts.put(((ReactionType) row[0]).name(), n);
            total += n;
        }
        String mine = userId == null ? null
                : reactionRepository.findByPostIdAndUserId(postId, userId).map(r -> r.getType().name()).orElse(null);
        return new ReactionSummary(counts, total, mine);
    }

    // 반응 남기기·바꾸기
    public ReactionSummary react(Long postId, Long userId, String typeName) {
        ReactionType type = parse(typeName);
        try {
            tx.executeWithoutResult(s -> save(postId, userId, type));
        } catch (DataIntegrityViolationException e) {
            // 같은 사람이 거의 동시에 두 번 눌러 둘 다 "아직 없음" 으로 보고 넣으려 한 경우:
            // 늦은 쪽은 UNIQUE 에 막힘 → 이제는 줄이 있으므로 다시 하면 "바꾸기" 가 됨
            tx.executeWithoutResult(s -> save(postId, userId, type));
        }
        return summary(postId, userId);
    }

    private void save(Long postId, Long userId, ReactionType type) {
        Optional<PostReaction> existing = reactionRepository.findByPostIdAndUserId(postId, userId);
        if (existing.isPresent()) {
            existing.get().change(type);
            return;
        }
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new IllegalArgumentException("해당 게시글이 존재하지 않습니다."));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 사용자를 찾을 수 없습니다."));
        reactionRepository.saveAndFlush(new PostReaction(post, user, type));
    }

    // 반응 취소 (없으면 그냥 지나감)
    @Transactional
    public ReactionSummary cancel(Long postId, Long userId) {
        reactionRepository.findByPostIdAndUserId(postId, userId).ifPresent(reactionRepository::delete);
        reactionRepository.flush();
        return summary(postId, userId);
    }

    // 인기글: 최근 days 일 동안 반응을 많이 받은 글 limit 개
    @Transactional(readOnly = true)
    public List<PopularPostResponse> popular(int days, int limit) {
        days = Math.max(1, Math.min(days, 30));
        limit = Math.max(1, Math.min(limit, 10));
        List<Object[]> rows = reactionRepository.findPopular(LocalDateTime.now().minusDays(days), PageRequest.of(0, limit));
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> ids = rows.stream().map(r -> (Long) r[0]).toList();
        Map<Long, Post> posts = postRepository.findByIdIn(ids).stream()
                .collect(Collectors.toMap(Post::getId, Function.identity()));
        Map<Long, Long> comments = commentCountsFor(ids);
        List<PopularPostResponse> result = new ArrayList<>();
        for (Object[] r : rows) {
            Post p = posts.get((Long) r[0]);
            if (p == null) continue;
            result.add(new PopularPostResponse(p.getId(), p.getTitle(), p.getUser().getName(),
                    (Long) r[1], comments.getOrDefault(p.getId(), 0L)));
        }
        return result;
    }

    // 목록용: 글 id 들의 반응 수
    @Transactional(readOnly = true)
    public Map<Long, Long> countsFor(Collection<Long> postIds) {
        return postIds.isEmpty() ? Map.of() : toMap(reactionRepository.countByPostIds(postIds));
    }

    // 목록용: 글 id 들의 댓글 수
    @Transactional(readOnly = true)
    public Map<Long, Long> commentCountsFor(Collection<Long> postIds) {
        return postIds.isEmpty() ? Map.of() : toMap(commentRepository.countByPostIds(postIds));
    }

    private static Map<Long, Long> toMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put((Long) row[0], (Long) row[1]);
        }
        return map;
    }

    private ReactionType parse(String name) {
        if (name == null) {
            throw new IllegalArgumentException("반응 종류를 고르세요.");
        }
        try {
            return ReactionType.valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("없는 반응 종류입니다.");
        }
    }
}
