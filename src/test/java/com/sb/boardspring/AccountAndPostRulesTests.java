package com.sb.boardspring;

import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.repository.PostRepository;
import com.sb.boardspring.repository.UserRepository;
import com.sb.boardspring.service.RefreshTokenService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// 비밀번호 변경과 글 입력 검사
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountAndPostRulesTests {
    @Autowired MockMvc mvc;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired JwtUtil jwt;
    @Autowired UserRepository users;
    @Autowired PostRepository posts;
    @Autowired PasswordEncoder encoder;
    @Autowired RefreshTokenService refreshTokens;

    User member;
    String token;

    @BeforeEach
    void setUp() {
        member = new User("회원", "account-rules@example.test", encoder.encode("old-password"));
        member.approve();
        users.saveAndFlush(member);
        token = jwt.createToken(member.getId(), member.getEmail(), "USER");
    }

    @Test
    void changesPasswordAndEndsOtherSessions() throws Exception {
        String otherDevice = refreshTokens.issue(member, "USER").refreshToken();
        Cookie mine = change("old-password", "new-password").andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty()).andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn().getResponse().getCookie("boardspring_refresh");
        assertThat(encoder.matches("new-password", member.getPassword())).isTrue();
        mvc.perform(post("/api/users/refresh").cookie(new Cookie("boardspring_refresh", otherDevice)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/users/refresh").cookie(mine)).andExpect(status().isOk());
    }

    @Test
    void loginThatOverlapsAPasswordChangeCannotBringTheOldPasswordBack() {
        // 로그인이 옛 비밀번호를 확인한 뒤, 다른 요청이 비밀번호를 바꾼 상황
        String changed = encoder.encode("new-password");
        em.createNativeQuery("update users set password = ?1 where id = ?2")
                .setParameter(1, changed).setParameter(2, member.getId()).executeUpdate();
        assertThatThrownBy(() -> refreshTokens.issueForLogin(member, "USER")).isInstanceOf(IllegalArgumentException.class);
        em.flush();
        em.clear();
        assertThat(users.findById(member.getId()).orElseThrow().getPassword()).isEqualTo(changed);
    }

    @Test
    void rejectsWrongOrWeakPasswords() throws Exception {
        change("old-password", "short").andExpect(status().isBadRequest());
        change("old-password", "        ").andExpect(status().isBadRequest());
        change("old-password", "가".repeat(25)).andExpect(status().isBadRequest());
        change("old-password", "old-password").andExpect(status().isBadRequest());
        change(null, null).andExpect(status().isBadRequest());
        for (int i = 0; i < 5; i++) change("wrong", "new-password").andExpect(status().isBadRequest());
        change("old-password", "new-password").andExpect(status().isTooManyRequests());
        assertThat(encoder.matches("old-password", member.getPassword())).isTrue();
        mvc.perform(put("/api/users/password").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void demoAccountCannotChangePassword() throws Exception {
        User demo = users.findByEmail("demo@boardspring.demo").orElseThrow();
        token = jwt.createToken(demo.getId(), demo.getEmail(), "USER");
        change("x", "new-password").andExpect(status().isForbidden());
    }

    @Test
    void validatesPostsOnCreateAndUpdate() throws Exception {
        Post existing = posts.save(new Post("원래 제목", "원래 내용", member));
        for (String[] bad : new String[][]{{null, "내용"}, {"   ", "내용"}, {"제목", null}, {"제목", " \\n "},
                {"가".repeat(201), "내용"}, {"제목", "가".repeat(20_001)}}) {
            send(post("/api/posts"), bad[0], bad[1]).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
            send(put("/api/posts/" + existing.getId()), bad[0], bad[1]).andExpect(status().isBadRequest());
        }
        assertThat(existing.getTitle()).isEqualTo("원래 제목");
        assertThat(existing.getContent()).isEqualTo("원래 내용");
        send(post("/api/posts"), " " + "가".repeat(200) + " ", "가".repeat(20_000)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("가".repeat(200)));
    }

    private ResultActions change(String current, String next) throws Exception {
        return mvc.perform(put("/api/users/password").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":" + quote(current) + ",\"newPassword\":" + quote(next) + "}"));
    }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                               String title, String content) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":" + quote(title) + ",\"content\":" + quote(content) + "}"));
    }

    private static String quote(String value) { return value == null ? "null" : "\"" + value + "\""; }
}
