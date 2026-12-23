package com.sb.boardspring;

import com.sb.boardspring.controller.SharedNoteCommentController;
import com.sb.boardspring.dto.CommentRequest;
import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.MemberNoteRepository;
import com.sb.boardspring.repository.PostRepository;
import com.sb.boardspring.repository.UserRepository;
import com.sb.boardspring.service.CommentService;
import com.sb.boardspring.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class NotificationFlowTests {
    @Autowired UserRepository users;
    @Autowired PostRepository posts;
    @Autowired MemberNoteRepository notes;
    @Autowired CommentService comments;
    @Autowired SharedNoteCommentController noteComments;
    @Autowired NotificationService notifications;

    @Test
    void commentCreatesOnlyOwnersNotificationsAndOnlyOwnerCanReadThem() {
        User owner = users.save(new User("작성자", "notification-owner@example.test", "unused"));
        User actor = users.save(new User("댓글 작성자", "notification-actor@example.test", "unused"));
        Post post = posts.save(new Post("테스트 글", "본문", owner));
        MemberNote note = notes.save(new MemberNote(owner, "공유 노트", "테스트", "본문", List.of()));
        note.setShared(true);

        comments.create(post.getId(), new CommentRequest("다른 사람이 쓴 댓글"), actor.getId());
        comments.create(post.getId(), new CommentRequest("내 글에 내가 쓴 댓글"), owner.getId());
        noteComments.create(note.getId(), new SharedNoteCommentController.Draft("공유 노트 댓글"), actor.getId());

        var page = notifications.list(owner.getId(), 0, 20);
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).extracting(NotificationService.Detail::targetPath)
                .containsExactly("/shared-notes/" + note.getId(), "/posts/" + post.getId());
        assertThat(notifications.unreadCount(owner.getId())).isEqualTo(2);
        assertThat(notifications.list(actor.getId(), 0, 20).getContent()).isEmpty();

        Long notificationId = page.getContent().get(0).id();
        assertThatThrownBy(() -> notifications.markRead(actor.getId(), notificationId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
        assertThat(notifications.markRead(owner.getId(), notificationId).readAt()).isNotNull();
        assertThat(notifications.unreadCount(owner.getId())).isEqualTo(1);
        assertThat(notifications.markAllRead(owner.getId())).isEqualTo(1);
        assertThat(notifications.unreadCount(owner.getId())).isZero();
        assertThat(notifications.markAllRead(owner.getId())).isZero();
    }
}
