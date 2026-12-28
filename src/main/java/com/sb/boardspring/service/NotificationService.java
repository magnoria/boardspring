package com.sb.boardspring.service;

import com.sb.boardspring.entity.Meetup;
import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.Notification;
import com.sb.boardspring.entity.NotificationType;
import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.entity.UserRole;
import com.sb.boardspring.entity.UserStatus;
import com.sb.boardspring.repository.NotificationRepository;
import com.sb.boardspring.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private final NotificationRepository notifications;
    private final UserRepository users;

    private static final List<NotificationType> MEETUP_TYPES = List.of(NotificationType.MEETUP_CREATED,
            NotificationType.MEETUP_CHANGED, NotificationType.MEETUP_REMINDER);
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("M월 d일 HH:mm");

    public record Detail(Long id, NotificationType type, String actorName, String detail, Long targetId,
                         String targetPath, Instant createdAt, Instant readAt) {
        static Detail from(Notification n) {
            String path = switch (n.getType()) {
                case POST_COMMENT, COMMENT_REPLY -> "/posts/" + n.getTargetId();
                case SHARED_NOTE_COMMENT -> "/shared-notes/" + n.getTargetId();
                case MEETUP_CREATED, MEETUP_CHANGED, MEETUP_REMINDER -> "/meetups/" + n.getTargetId();
                case MEETUP_CANCELED -> "/meetups";   // 일정이 없어졌으므로 목록으로
                case SIGNUP_REQUEST -> "/admin/users";
            };
            return new Detail(n.getId(), n.getType(), n.getActorName(), n.getDetail(), n.getTargetId(),
                    path, n.getCreatedAt(), n.getReadAt());
        }
    }

    // 아래 메서드는 호출한 저장 트랜잭션에 함께 참여한다. 댓글·일정이 롤백되면 알림도 남지 않는다.
    public void postComment(Post post, Long commentId, User actor) {
        save(post.getUser(), NotificationType.POST_COMMENT, commentId, post.getId(), actor, post.getTitle());
    }

    // recipient: 답글을 받은 댓글을 쓴 사람
    public void commentReply(User recipient, Post post, Long replyId, User actor) {
        save(recipient, NotificationType.COMMENT_REPLY, replyId, post.getId(), actor, post.getTitle());
    }

    public void sharedNoteComment(MemberNote note, Long commentId, User actor) {
        save(note.getUser(), NotificationType.SHARED_NOTE_COMMENT, commentId, note.getId(), actor, note.getTitle());
    }

    public void postCommentDeleted(Long commentId) {
        notifications.deleteBySource(NotificationType.POST_COMMENT, commentId);
        notifications.deleteBySource(NotificationType.COMMENT_REPLY, commentId);
    }

    public void sharedNoteCommentDeleted(Long commentId) {
        notifications.deleteBySource(NotificationType.SHARED_NOTE_COMMENT, commentId);
    }

    public void postDeleted(Long postId) {
        notifications.deleteByTarget(List.of(NotificationType.POST_COMMENT, NotificationType.COMMENT_REPLY), postId);
    }

    public void meetupCreated(Meetup meetup, Collection<User> recipients) {
        saveForMeetup(meetup, NotificationType.MEETUP_CREATED, meetup.getCreator(), recipients);
    }

    // 여러 번 바꿔도 알림은 마지막 것 하나만. 하루 전 알림은 새 날짜에 맞춰 다시 가도록 지운다
    public void meetupChanged(Meetup meetup, Collection<User> recipients) {
        notifications.deleteByTarget(List.of(NotificationType.MEETUP_CHANGED, NotificationType.MEETUP_REMINDER), meetup.getId());
        saveForMeetup(meetup, NotificationType.MEETUP_CHANGED, meetup.getCreator(), recipients);
    }

    // 일정이 지워지면 옛 알림은 갈 곳이 없으므로 지운다. recipients 가 있으면 취소를 알린다
    public void meetupDeleted(Meetup meetup, User actor, Collection<User> recipients) {
        notifications.deleteByTarget(MEETUP_TYPES, meetup.getId());
        saveForMeetup(meetup, NotificationType.MEETUP_CANCELED, actor, recipients);
    }

    // 만든 사람도 받는다
    void meetupReminder(Meetup meetup, User recipient) {
        notifications.save(new Notification(recipient, NotificationType.MEETUP_REMINDER, meetup.getId(), meetup.getId(),
                nameOf(meetup.getCreator()), describe(meetup)));
    }

    // 가입 신청을 관리자 모두에게 알린다
    @Transactional
    public void signupRequested(User applicant) {
        users.findByRoleAndStatus(UserRole.ADMIN, UserStatus.APPROVED).forEach(admin ->
                save(admin, NotificationType.SIGNUP_REQUEST, applicant.getId(), applicant.getId(), applicant, null));
    }

    // 승인·거절을 마친 신청은 더 볼 일이 없으므로 모든 관리자의 알림에서 지운다
    public void signupHandled(Long applicantId) {
        notifications.deleteBySource(NotificationType.SIGNUP_REQUEST, applicantId);
    }

    private void saveForMeetup(Meetup meetup, NotificationType type, User actor, Collection<User> recipients) {
        recipients.forEach(user -> save(user, type, meetup.getId(), meetup.getId(), actor, describe(meetup)));
    }

    private static String describe(Meetup meetup) {
        return meetup.getTitle() + " · " + meetup.getStartsAt().format(WHEN);
    }

    private void save(User recipient, NotificationType type, Long sourceId, Long targetId, User actor, String detail) {
        if (recipient.getId().equals(actor.getId())) return;
        notifications.save(new Notification(recipient, type, sourceId, targetId, nameOf(actor), detail));
    }

    private static String nameOf(User user) {
        return user.getName() == null || user.getName().isBlank() ? "회원" : user.getName();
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
