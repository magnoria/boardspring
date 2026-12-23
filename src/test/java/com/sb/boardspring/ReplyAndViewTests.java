package com.sb.boardspring;

import com.sb.boardspring.dto.CommentRequest;
import com.sb.boardspring.dto.CommentResponse;
import com.sb.boardspring.entity.Meetup;
import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.repository.*;
import com.sb.boardspring.service.CommentService;
import com.sb.boardspring.service.MeetupService;
import com.sb.boardspring.service.NotificationService;
import com.sb.boardspring.service.PostService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static com.sb.boardspring.entity.NotificationType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// 답글, 조회수, 일정 달력
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReplyAndViewTests {
    @Autowired MockMvc mvc;
    @Autowired JwtUtil jwt;
    @Autowired EntityManager em;
    @Autowired UserRepository users;
    @Autowired PostRepository posts;
    @Autowired PostService postService;
    @Autowired CommentRepository commentRepository;
    @Autowired CommentService comments;
    @Autowired NotificationService notifications;
    @Autowired MeetupRepository meetups;
    @Autowired MeetupService meetupService;

    User author, first, second;
    Post post;

    @BeforeEach
    void setUp() {
        author = member("author");
        first = member("first");
        second = member("second");
        post = posts.saveAndFlush(new Post("답글 시험", "본문", author));
    }

    @Test
    void replyToAReplyStaysInOneLevelAndTellsThePersonAnswered() {
        Long root = write(first, "댓글", null);
        Long reply = write(second, "답글", root);
        Long again = write(first, "@second 답글의 답글", reply);
        assertThat(list()).extracting(CommentResponse::id).containsExactly(root, reply, again);
        assertThat(list()).extracting(CommentResponse::parentId).containsExactly(null, root, root);
        assertThat(types(first)).containsExactly(COMMENT_REPLY);
        assertThat(types(second)).containsExactly(COMMENT_REPLY);
        assertThat(types(author)).containsExactly(POST_COMMENT, POST_COMMENT, POST_COMMENT);
        assertThat(notifications.list(first.getId(), 0, 20).getContent().get(0).targetPath()).isEqualTo("/posts/" + post.getId());
    }

    @Test
    void postAuthorGetsOneNotificationWhenTheirOwnCommentIsAnswered() {
        Long root = write(author, "글쓴이 댓글", null);
        write(first, "답글", root);
        write(author, "내 댓글에 내가 단 답글", root);
        assertThat(types(author)).containsExactly(COMMENT_REPLY);
    }

    @Test
    void deletingAnAnsweredCommentKeepsTheRepliesUntilTheLastOneGoes() {
        Long root = write(first, "지울 댓글", null);
        Long reply = write(second, "남을 답글", root);
        erase(root, first);
        CommentResponse hidden = list().get(0);
        assertThat(hidden.deleted()).isTrue();
        assertThat(hidden.content()).isNull();
        assertThat(hidden.userName()).isNull();
        assertThat(commentRepository.countByPostIds(List.of(post.getId())).get(0)[1]).isEqualTo(1L);
        assertThat(commentRepository.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(first.getId())).isEmpty();
        assertThatThrownBy(() -> write(second, "지운 댓글에 답글", root)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> comments.update(root, new CommentRequest("되살리기"), first.getId())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> erase(root, first)).isInstanceOf(IllegalArgumentException.class);

        erase(reply, second);
        assertThat(list()).isEmpty();
        assertThat(types(first)).isEmpty();
        assertThat(types(author)).isEmpty();
    }

    @Test
    void deletingAReplyKeepsALiveComment() {
        Long root = write(first, "댓글", null);
        erase(write(second, "답글", root), second);
        assertThat(list()).extracting(CommentResponse::id).containsExactly(root);
        erase(root, first);
        assertThat(list()).isEmpty();
    }

    @Test
    void rejectsReplyAcrossPostsAndDeletesPostsWithReplies() throws Exception {
        Long root = write(first, "댓글", null);
        write(second, "답글", root);
        Post other = posts.saveAndFlush(new Post("다른 글", "본문", author));
        assertThatThrownBy(() -> comments.create(other.getId(), new CommentRequest("엉뚱한 글", root), second.getId()))
                .isInstanceOf(IllegalArgumentException.class);
        mvc.perform(delete("/api/posts/" + post.getId()).header("Authorization", token(author))).andExpect(status().isOk());
        assertThat(posts.existsById(post.getId())).isFalse();
        assertThat(types(first)).isEmpty();
    }

    @Test
    void replyOverHttpAndOldRequestsWithoutParentStillWork() throws Exception {
        Long root = write(first, "댓글", null);
        for (String body : List.of("{\"content\":\"예전 방식\"}", "{\"content\":\"답글\",\"parentId\":" + root + "}")) {
            mvc.perform(post("/api/posts/" + post.getId() + "/comments").header("Authorization", token(second))
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        }
        assertThat(list()).extracting(CommentResponse::parentId).containsExactly(null, null, root);
    }

    @Test
    void anyoneCanAddAViewAndEditingDoesNotResetIt() throws Exception {
        String url = "/api/posts/" + post.getId();
        mvc.perform(post(url + "/views")).andExpect(status().isOk()).andExpect(jsonPath("$.viewCount").value(1));
        Post loaded = posts.findById(post.getId()).orElseThrow();
        posts.addView(post.getId());   // 수정하는 사이에 다른 사람이 봄
        loaded.setTitle("고친 제목");
        posts.saveAndFlush(loaded);
        em.clear();
        mvc.perform(get(url)).andExpect(jsonPath("$.viewCount").value(2)).andExpect(jsonPath("$.title").value("고친 제목"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        mvc.perform(get("/api/posts")).andExpect(jsonPath("$.content[0].viewCount").value(2));
        mvc.perform(post("/api/posts/999999999/views")).andExpect(status().isBadRequest());
    }

    @Test
    void calendarShowsOneMonthToMembersOnly() throws Exception {
        for (String day : List.of("2030-01-31T23:59", "2030-02-01T00:00", "2030-02-28T23:59", "2030-03-01T00:00", "2020-02-10T10:00")) {
            meetups.save(new Meetup(author, day, "서울역", null, LocalDateTime.parse(day)));
        }
        assertThat(meetupService.calendar(first.getId(), YearMonth.of(2030, 2)))
                .extracting(MeetupService.CalendarItem::title).containsExactly("2030-02-01T00:00", "2030-02-28T23:59");
        assertThat(meetupService.calendar(first.getId(), YearMonth.of(2020, 2)).get(0).past()).isTrue();
        mvc.perform(get("/api/meetups/calendar?month=2030-02").header("Authorization", token(first)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        User demo = users.findByEmail("demo@boardspring.demo").orElseThrow();
        mvc.perform(get("/api/meetups/calendar?month=2030-02").header("Authorization", token(demo))).andExpect(status().isForbidden());
        mvc.perform(get("/api/meetups/calendar?month=2030-02")).andExpect(status().isForbidden());
    }

    private User member(String name) {
        User user = new User(name, "reply-" + name + "@example.test", "unused");
        user.approve();
        return users.saveAndFlush(user);
    }

    private String token(User user) { return "Bearer " + jwt.createToken(user.getId(), user.getEmail(), "USER"); }

    private Long write(User user, String content, Long parentId) {
        Long id = comments.create(post.getId(), new CommentRequest(content, parentId), user.getId()).id();
        em.flush();
        em.clear();
        return id;
    }

    private void erase(Long id, User user) {
        comments.delete(id, user.getId(), false);
        em.flush();
        em.clear();
    }

    private List<CommentResponse> list() { return comments.list(post.getId()); }

    private List<com.sb.boardspring.entity.NotificationType> types(User user) {
        return notifications.list(user.getId(), 0, 20).getContent().stream().map(NotificationService.Detail::type).toList();
    }
}
