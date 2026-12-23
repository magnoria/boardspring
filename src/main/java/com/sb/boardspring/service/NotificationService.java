package com.sb.boardspring.service;

import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.Notification;
import com.sb.boardspring.entity.NotificationType;
import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private final NotificationRepository notifications;

    public record Detail(Long id, NotificationType type, String actorName, Long targetId,
                         String targetPath, Instant createdAt, Instant readAt) {
        static Detail from(Notification n) {
            String path = n.getType() == NotificationType.POST_COMMENT
                    ? "/posts/" + n.getTargetId() : "/shared-notes/" + n.getTargetId();
            return new Detail(n.getId(), n.getType(), n.getActorName(), n.getTargetId(),
                    path, n.getCreatedAt(), n.getReadAt());
        }
    }

    // 호출한 댓글 저장 트랜잭션에 함께 참여한다. 댓글이 롤백되면 알림도 남지 않는다.
    public void postComment(Post post, Long commentId, User actor) {
        save(post.getUser(), NotificationType.POST_COMMENT, commentId, post.getId(), actor);
    }

    public void sharedNoteComment(MemberNote note, Long commentId, User actor) {
        save(note.getUser(), NotificationType.SHARED_NOTE_COMMENT, commentId, note.getId(), actor);
    }

    private void save(User recipient, NotificationType type, Long sourceId, Long targetId, User actor) {
        if (recipient.getId().equals(actor.getId())) return;
        String actorName = actor.getName() == null || actor.getName().isBlank() ? "회원" : actor.getName();
        notifications.save(new Notification(recipient, type, sourceId, targetId, actorName));
    }

    @Transactional(readOnly = true)
    public Page<Detail> list(Long userId, int page, int size) {
        requireUser(userId);
        if (page < 0 || size < 1 || size > 50)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지와 크기를 확인하세요.");
        return notifications.findByRecipientId(userId, PageRequest.of(page, size, Sort.by("id").descending()))
                .map(Detail::from);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        requireUser(userId);
        return notifications.countByRecipientIdAndReadAtIsNull(userId);
    }

    @Transactional
    public Detail markRead(Long userId, Long id) {
        requireUser(userId);
        Notification notification = notifications.findByIdAndRecipientId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        notification.markRead();
        return Detail.from(notification);
    }

    @Transactional
    public int markAllRead(Long userId) {
        requireUser(userId);
        return notifications.markAllRead(userId, Instant.now());
    }

    private void requireUser(Long userId) {
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
}
