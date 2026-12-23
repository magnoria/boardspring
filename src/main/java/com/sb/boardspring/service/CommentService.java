package com.sb.boardspring.service;

import com.sb.boardspring.dto.CommentRequest;
import com.sb.boardspring.dto.CommentResponse;
import com.sb.boardspring.entity.Comment;
import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.CommentRepository;
import com.sb.boardspring.repository.PostRepository;
import com.sb.boardspring.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CommentService {

    public static final int MAX_LENGTH = 1000;

    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final ActivityLogService activityLog;
    private final NotificationService notificationService;

    public CommentService(CommentRepository commentRepository, PostRepository postRepository,
                          UserRepository userRepository, ActivityLogService activityLog,
                          NotificationService notificationService) {
        this.commentRepository = commentRepository;
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.activityLog = activityLog;
        this.notificationService = notificationService;
    }

    // 누구나 (SecurityConfig: GET /api/posts/** permitAll)
    @Transactional(readOnly = true)
    public List<CommentResponse> list(Long postId) {
        findPost(postId);
        return commentRepository.findByPostIdOrderByIdAsc(postId).stream().map(CommentResponse::from).toList();
    }

    @Transactional
    public CommentResponse create(Long postId, CommentRequest req, Long userId) {
        String content = validate(req);
        Post post = findPost(postId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 사용자를 찾을 수 없습니다."));
        if (req.parentId() != null) {
            return reply(post, user, content, req.parentId());
        }
        Comment saved = commentRepository.save(new Comment(post, user, content));
        notificationService.postComment(post, saved.getId(), user);
        activityLog.record(ActivityLogService.USER, "COMMENT_CREATE", userId, "COMMENT", saved.getId(),
                "글 #" + postId + " 에 댓글: " + content);
        return CommentResponse.from(saved);
    }

    private CommentResponse reply(Post post, User user, String content, Long targetId) {
        Comment root = lockThread(targetId);
        Comment target = find(targetId);
        if (!target.getPost().getId().equals(post.getId())) {
            throw new IllegalArgumentException("이 글의 댓글이 아닙니다.");
        }
        Comment saved = commentRepository.save(new Comment(post, user, content, root));
        // 글쓴이의 댓글에 단 답글이면 답글 알림 하나만 보낸다
        notificationService.commentReply(target.getUser(), post, saved.getId(), user);
        if (!post.getUser().getId().equals(target.getUser().getId())) {
            notificationService.postComment(post, saved.getId(), user);
        }
        activityLog.record(ActivityLogService.USER, "COMMENT_CREATE", user.getId(), "COMMENT", saved.getId(),
                "글 #" + post.getId() + " 에 답글: " + content);
        return CommentResponse.from(saved);
    }

    // 수정은 본인만 (관리자도 남의 댓글은 못 고침 — 글과 같은 규칙)
    @Transactional
    public CommentResponse update(Long commentId, CommentRequest req, Long userId) {
        String content = validate(req);
        lockThread(commentId);   // 삭제와 겹쳐도 지운 댓글이 되살아나지 않게
        Comment comment = find(commentId);
        if (!comment.getUser().getId().equals(userId)) {
            throw new IllegalArgumentException("본인 댓글만 수정할 수 있습니다.");
        }
        comment.edit(content);
        commentRepository.flush();
        activityLog.record(ActivityLogService.USER, "COMMENT_UPDATE", userId, "COMMENT", commentId,
                "글 #" + comment.getPost().getId() + " 의 댓글 수정: " + content);
        return CommentResponse.from(comment);
    }

    // 삭제는 본인 또는 관리자 (장난 댓글 정리). 관리자가 남의 댓글을 지우면 "관리자 활동"으로 기록
    @Transactional
    public void delete(Long commentId, Long userId, boolean isAdmin) {
        Comment root = lockThread(commentId);
        Comment comment = find(commentId);
        boolean mine = comment.getUser().getId().equals(userId);
        if (!mine && !isAdmin) {
            throw new IllegalArgumentException("본인 댓글만 삭제할 수 있습니다.");
        }
        String detail = "글 #" + comment.getPost().getId() + " 의 댓글 삭제 (작성자 "
                + comment.getUser().getName() + "): " + comment.getContent();
        if (commentRepository.existsByParentId(commentId)) {
            comment.hide();
        } else {
            commentRepository.delete(comment);
            commentRepository.flush();
            // 자리만 남아 있던 댓글의 마지막 답글이 지워지면 그 자리도 치운다
            if (root.isDeleted() && !commentRepository.existsByParentId(root.getId())) {
                commentRepository.delete(root);
            }
        }
        notificationService.postCommentDeleted(commentId);
        commentRepository.flush();
        activityLog.record(mine ? ActivityLogService.USER : ActivityLogService.ADMIN, "COMMENT_DELETE",
                userId, "COMMENT", commentId, detail);
    }

    private String validate(CommentRequest req) {
        if (req == null || req.content() == null || req.content().isBlank()) {
            throw new IllegalArgumentException("댓글 내용을 입력하세요.");
        }
        String content = req.content().trim();
        if (content.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("댓글은 " + MAX_LENGTH + "자 이하로 입력하세요.");
        }
        return content;
    }

    private Post findPost(Long postId) {
        return postRepository.findById(postId)
                .orElseThrow(() -> new IllegalArgumentException("해당 게시글이 존재하지 않습니다."));
    }

    private Comment find(Long id) {
        return commentRepository.findById(id).filter(comment -> !comment.isDeleted())
                .orElseThrow(CommentService::notFound);
    }

    // 댓글을 읽기 전에 잠가야, 기다리는 동안 바뀐 내용을 보게 된다
    private Comment lockThread(Long commentId) {
        return commentRepository.findRootId(commentId).flatMap(commentRepository::findByIdForUpdate)
                .orElseThrow(CommentService::notFound);
    }

    private static IllegalArgumentException notFound() {
        return new IllegalArgumentException("해당 댓글이 존재하지 않습니다.");
    }
}
