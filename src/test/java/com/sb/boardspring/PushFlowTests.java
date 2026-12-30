package com.sb.boardspring;

import com.sb.boardspring.dto.CommentRequest;
import com.sb.boardspring.dto.PasswordChangeRequest;
import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.repository.PostRepository;
import com.sb.boardspring.repository.PushSubscriptionRepository;
import com.sb.boardspring.repository.UserRepository;
import com.sb.boardspring.service.CommentService;
import com.sb.boardspring.service.UserService;
import com.sb.boardspring.service.WebPush;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.AdditionalMatchers.and;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// 저장이 확정된 뒤에 보내므로, 이 시험은 롤백하지 않고 끝에 직접 지운다
@SpringBootTest
@AutoConfigureMockMvc
class PushFlowTests {
    static final String KEY = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
    static final String AUTH = "BTBZMqHH6r4Tts7J_aSIgg";
    static final String PHONE = "https://fcm.googleapis.com/fcm/send/phone";

    @Autowired MockMvc mvc;
    @Autowired JwtUtil jwt;
    @Autowired UserRepository users;
    @Autowired PostRepository posts;
    @Autowired PushSubscriptionRepository devices;
    @Autowired CommentService comments;
    @Autowired UserService userService;
    @Autowired PasswordEncoder encoder;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean WebPush webPush;

    User owner;
    User actor;
    Post post;

    @BeforeEach
    void setUp() throws Exception {
        when(webPush.publicKey()).thenReturn("test-key");
        when(webPush.send(any(), any(), any(), any())).thenReturn(201);
        owner = member("push-owner@example.test");
        actor = member("push-actor@example.test");
        post = posts.save(new Post("푸시 시험 글", "본문", owner));
    }

    User member(String email) {
        User user = new User("민지", email, encoder.encode("right-password"));
        user.approve();
        return users.save(user);
    }

    @AfterEach
    void clean() {
        reset(webPush);
        for (String sql : List.of("delete from comments where post_id = " + post.getId(), "delete from posts where id = " + post.getId()))
            jdbc.update(sql);
        jdbc.update("delete from notifications where type = 'ADMIN_MESSAGE'");
        jdbc.update("delete from announcements");
        for (User user : List.of(owner, actor)) {
            jdbc.update("delete from activity_logs where actor_id = ?", user.getId());
            jdbc.update("delete from users where id = ?", user.getId());
        }
    }

    ResultActions register(User user, String endpoint, String key, String auth) throws Exception {
        return register(jwt.createToken(user.getId(), user.getEmail(), "USER"), endpoint, key, auth);
    }

    ResultActions register(String token, String endpoint, String key, String auth) throws Exception {
        return mvc.perform(post("/api/me/push").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + token)
                .content("{\"endpoint\":\"" + endpoint + "\",\"keys\":{\"p256dh\":\"" + key + "\",\"auth\":\"" + auth + "\"}}"));
    }

    long devicesOf(User user) { return devices.findByUserIdOrderByIdAsc(user.getId()).size(); }

    @Test
    void commentReachesTheOwnersDevicesOnlyAfterItIsSaved() throws Exception {
        register(owner, PHONE, KEY, AUTH).andExpect(status().isNoContent());
        verify(webPush, timeout(3000)).send(eq(PHONE), eq(KEY), eq(AUTH), contains("알림을 켰습니다"));
        register(owner, PHONE, KEY, AUTH).andExpect(status().isNoContent());   // 화면을 다시 열어도 하나
        assertThat(devicesOf(owner)).isEqualTo(1);

        tx.executeWithoutResult(status -> {
            comments.create(post.getId(), new CommentRequest("취소된 댓글"), actor.getId());
            status.setRollbackOnly();
        });
        comments.create(post.getId(), new CommentRequest("내가 쓴 댓글"), owner.getId());
        comments.create(post.getId(), new CommentRequest("저장된 댓글"), actor.getId());
        verify(webPush, timeout(3000)).send(eq(PHONE), any(), any(), and(contains("\"새 댓글\""),
                and(contains("민지님 · 푸시 시험 글"), contains("\"path\":\"/posts/" + post.getId() + "\""))));
        verify(webPush, after(300).times(2)).send(any(), any(), any(), any());
    }

    @Test
    void forgetsDevicesThatAreGoneButKeepsThemOnOtherErrors() throws Exception {
        register(owner, PHONE, KEY, AUTH);
        verify(webPush, timeout(3000)).send(any(), any(), any(), any());
        when(webPush.send(any(), any(), any(), any())).thenReturn(500).thenThrow(new java.io.IOException("x")).thenReturn(410);
        for (int i = 0; i < 2; i++) comments.create(post.getId(), new CommentRequest("댓글"), actor.getId());
        verify(webPush, timeout(3000).times(3)).send(any(), any(), any(), any());
        assertThat(devicesOf(owner)).isEqualTo(1);
        comments.create(post.getId(), new CommentRequest("댓글"), actor.getId());
        verify(webPush, timeout(3000).times(4)).send(any(), any(), any(), any());
        for (int i = 0; i < 30 && devicesOf(owner) > 0; i++) Thread.sleep(100);
        assertThat(devicesOf(owner)).isZero();
    }

    @Test
    void refusesStrangersDemoAndUnknownServers() throws Exception {
        mvc.perform(post("/api/me/push").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().is4xxClientError());
        register(owner, "https://127.0.0.1/admin", KEY, AUTH).andExpect(status().isBadRequest());
        register(owner, PHONE, "AAAA", AUTH).andExpect(status().isBadRequest());
        mvc.perform(post("/api/me/push").contentType(MediaType.APPLICATION_JSON).content("{}")
                .header("Authorization", "Bearer " + jwt.createToken(owner.getId(), owner.getEmail(), "USER"))).andExpect(status().isBadRequest());
        User demo = users.findByEmail("demo@boardspring.demo").orElseThrow();
        register(demo, PHONE, KEY, AUTH).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(containsString("체험")));
        jdbc.update("update users set status = 'REJECTED' where id = ?", actor.getId());
        register(actor, PHONE, KEY, AUTH).andExpect(status().isForbidden());
        when(webPush.publicKey()).thenReturn(null);
        register(owner, PHONE, KEY, AUTH).andExpect(status().isServiceUnavailable());
        verify(webPush, after(200).never()).send(any(), any(), any(), any());
    }

    @Test
    void deviceFollowsTheMemberAndPasswordChangeCutsAllDevices() throws Exception {
        for (int i = 0; i < 12; i++) register(owner, PHONE + i, KEY, AUTH).andExpect(status().isNoContent());
        assertThat(devices.findByUserIdOrderByIdAsc(owner.getId())).hasSize(10).first()
                .satisfies(device -> assertThat(device.getEndpoint()).isEqualTo(PHONE + 2));
        register(actor, PHONE + 5, KEY, AUTH).andExpect(status().isNoContent());
        assertThat(devicesOf(owner)).isEqualTo(9);
        // 확인 알림은 방금 켠 기기에만 간다
        verify(webPush, after(500).times(13)).send(any(), any(), any(), contains("알림을 켰습니다"));
        String oldToken = jwt.createToken(owner.getId(), owner.getEmail(), "USER");
        Thread.sleep(1100);   // 토큰의 시각은 초 단위
        String newToken = userService.changePassword(owner.getId(), new PasswordChangeRequest("right-password", "next-password")).accessToken();
        assertThat(devicesOf(owner)).isZero();
        register(oldToken, PHONE, KEY, AUTH).andExpect(status().isUnauthorized());   // 잃어버린 휴대폰
        assertThat(devicesOf(owner)).isZero();
        register(newToken, PHONE, KEY, AUTH).andExpect(status().isNoContent());
        assertThat(devicesOf(actor)).isEqualTo(1);
        jdbc.update("update users set status = 'REJECTED' where id = ?", actor.getId());
        assertThat(devices.findSendable(actor.getId())).isEmpty();
    }

    ResultActions announce(String role, String json) throws Exception {
        return mvc.perform(post("/api/admin/announcements").contentType(MediaType.APPLICATION_JSON).content(json)
                .header("Authorization", "Bearer " + jwt.createToken(actor.getId(), actor.getEmail(), role)));
    }

    @Test
    void adminMessageReachesTheChosenBellAndDevice() throws Exception {
        register(owner, PHONE, KEY, AUTH);
        verify(webPush, timeout(3000)).send(any(), any(), any(), any());
        Long demo = users.findByEmail("demo@boardspring.demo").orElseThrow().getId();
        String draft = "{\"title\":\" 점검 안내 \",\"body\":\"오늘 밤\\n잠시 멈춥니다\",";

        announce("USER", draft + "\"all\":true}").andExpect(status().isForbidden());
        announce("ADMIN", draft + "\"all\":true}").andExpect(status().isForbidden());   // 토큰만 관리자
        jdbc.update("update users set role = 'ADMIN' where id = ?", actor.getId());
        announce("ADMIN", draft + "\"all\":false}").andExpect(status().isBadRequest());
        announce("ADMIN", draft + "\"userIds\":[]}").andExpect(status().isBadRequest());
        announce("ADMIN", draft + "\"userIds\":[" + demo + "]}").andExpect(status().isBadRequest());
        for (String bad : List.of("{\"title\":\" \",\"body\":\"x\",\"all\":true}", "{\"title\":\"x\",\"body\":\"" + "가".repeat(151) + "\",\"all\":true}"))
            announce("ADMIN", bad).andExpect(status().isBadRequest());

        announce("ADMIN", draft + "\"userIds\":[" + owner.getId() + "]}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.recipientCount").value(1));
        verify(webPush, timeout(3000)).send(eq(PHONE), any(), any(),
                and(contains("\"title\":\"점검 안내\""), contains("\"body\":\"오늘 밤 잠시 멈춥니다\"")));
        assertThat(bell(owner)).containsExactly("점검 안내\n오늘 밤 잠시 멈춥니다");
        assertThat(bell(actor)).isEmpty();

        announce("ADMIN", draft + "\"all\":true}").andExpect(status().isCreated());
        assertThat(bell(owner)).hasSize(2);
        assertThat(bell(actor)).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from notifications where recipient_id = ?", Long.class, demo)).isZero();
        mvc.perform(get("/api/admin/announcements/recipients")
                .header("Authorization", "Bearer " + jwt.createToken(actor.getId(), actor.getEmail(), "ADMIN")))
                .andExpect(jsonPath("$[?(@.id == " + owner.getId() + ")].push").value(true))
                .andExpect(jsonPath("$[?(@.id == " + demo + ")]").isEmpty());
    }

    List<String> bell(User user) {
        return jdbc.queryForList("select detail from notifications where recipient_id = ? and type = 'ADMIN_MESSAGE' order by id", String.class, user.getId());
    }
}
