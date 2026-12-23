package com.sb.boardspring;

import com.sb.boardspring.entity.NotificationType;
import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.dto.CommentRequest;
import com.sb.boardspring.repository.PostRepository;
import com.sb.boardspring.repository.UserRepository;
import com.sb.boardspring.service.CommentService;
import com.sb.boardspring.service.MeetupReminderJob;
import com.sb.boardspring.service.MeetupService;
import com.sb.boardspring.service.MeetupService.Draft;
import com.sb.boardspring.service.NotificationService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static com.sb.boardspring.entity.NotificationType.*;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "files.dir=./build/test-files")
@Transactional
class MeetupNotificationTests {
    @Autowired MeetupService meetups;
    @Autowired MeetupReminderJob reminders;
    @Autowired NotificationService notifications;
    @Autowired CommentService comments;
    @Autowired UserRepository users;
    @Autowired PostRepository posts;
    @Autowired EntityManager em;
    @Autowired Clock clock;

    User host, guest, quiet;
    LocalDateTime tomorrow;

    @BeforeEach
    void setUp() {
        host = member("host");
        guest = member("guest");
        quiet = member("quiet");
        tomorrow = LocalDate.now(clock).plusDays(1).atTime(18, 30);
    }

    @Test
    void newMeetupTellsApprovedMembersOnly() {
        User pending = users.save(new User("pending", "bell-pending@example.test", "unused"));
        User demo = users.findByEmail("demo@boardspring.demo").orElseThrow();
        Long id = create(tomorrow);
        var mine = notifications.list(guest.getId(), 0, 20).getContent();
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).targetPath()).isEqualTo("/meetups/" + id);
        assertThat(mine.get(0).detail()).startsWith("모임 · ").endsWith("18:30");
        assertThat(types(quiet)).containsExactly(MEETUP_CREATED);
        for (User user : List.of(host, pending, demo)) assertThat(types(user)).isEmpty();
    }

    @Test
    void changeTellsThoseWhoAnsweredAndKeepsOnlyTheLatest() {
        Long id = create(tomorrow);
        meetups.attend(id, false, guest.getId());
        meetups.update(id, new Draft("새 제목", "서울역", "설명만 바꿈", tomorrow), host.getId());
        assertThat(types(guest)).containsExactly(MEETUP_CREATED);
        meetups.update(id, new Draft("새 제목", "용산역", null, tomorrow), host.getId());
        meetups.update(id, new Draft("새 제목", "용산역", null, tomorrow.plusDays(3)), host.getId());
        assertThat(types(guest)).containsExactly(MEETUP_CHANGED, MEETUP_CREATED);
        assertThat(types(quiet)).containsExactly(MEETUP_CREATED);
        assertThat(types(host)).isEmpty();
    }

    @Test
    void reminderGoesOnceToAttendeesOfTomorrowAndAgainAfterTheDateMoves() {
        Long id = create(tomorrow);
        create(tomorrow.plusDays(1));
        reminders.remind();
        reminders.remind();
        assertThat(types(host)).containsExactly(MEETUP_REMINDER);
        meetups.attend(id, true, guest.getId());
        reminders.remind();
        assertThat(types(guest)).containsOnlyOnce(MEETUP_REMINDER);
        assertThat(types(quiet)).doesNotContain(MEETUP_REMINDER);

        meetups.update(id, new Draft("모임", "서울역", null, tomorrow.plusDays(5)), host.getId());
        assertThat(types(host)).isEmpty();
        meetups.update(id, new Draft("모임", "서울역", null, tomorrow.plusHours(1)), host.getId());
        reminders.remind();
        assertThat(types(host)).containsExactly(MEETUP_REMINDER);
    }

    @Test
    void deletingReplacesOldNotificationsWithOneCancellationForAttendees() {
        Long id = create(tomorrow);
        meetups.attend(id, true, guest.getId());
        reminders.remind();
        meetups.delete(id, host.getId());
        em.flush();
        em.clear();
        assertThat(types(guest)).containsExactly(MEETUP_CANCELED);
        assertThat(notifications.list(guest.getId(), 0, 20).getContent().get(0).targetPath()).isEqualTo("/meetups");
        assertThat(types(quiet)).isEmpty();
        assertThat(types(host)).isEmpty();
    }

    @Test
    void deletingAPastRecordIsNotACancellation() {
        Long id = create(tomorrow);
        meetups.attend(id, true, guest.getId());
        em.flush();
        em.createQuery("update Meetup m set m.startsAt = :past where m.id = :id")
                .setParameter("past", tomorrow.minusDays(3)).setParameter("id", id).executeUpdate();
        em.clear();
        meetups.delete(id, host.getId());
        assertThat(types(guest)).isEmpty();
    }

    @Test
    void deletedCommentLeavesNoNotification() {
        Post post = posts.save(new Post("글", "본문", host));
        Long comment = comments.create(post.getId(), new CommentRequest("댓글"), guest.getId()).id();
        assertThat(types(host)).containsExactly(POST_COMMENT);
        comments.delete(comment, guest.getId(), false);
        assertThat(types(host)).isEmpty();
    }

    private Long create(LocalDateTime when) {
        return meetups.create(new Draft("모임", "서울역", null, when), host.getId()).id();
    }

    private List<NotificationType> types(User user) {
        return notifications.list(user.getId(), 0, 50).getContent().stream().map(NotificationService.Detail::type).toList();
    }

    private User member(String name) {
        User user = new User(name, "bell-" + name + "@example.test", "unused");
        user.approve();
        return users.save(user);
    }
}
