package com.sb.boardspring;

import com.sb.boardspring.entity.User;
import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// 가입 입력 검사, 이메일 대소문자, 가입 신청 알림, 오류 안내 문구
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SignupAndLoginRulesTests {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtUtil jwt;

    User admin;
    User member;

    @BeforeEach
    void setUp() {
        admin = new User("관리자", "signup-admin@example.test", "unused");
        ReflectionTestUtils.setField(admin, "role", com.sb.boardspring.entity.UserRole.ADMIN);
        admin.approve();
        member = new User("회원", "signup-member@example.test", encoder.encode("right-password"));
        member.approve();
        users.saveAndFlush(admin);
        users.saveAndFlush(member);
    }

    @Test
    void rejectsBadSignupsWithAReason() throws Exception {
        long before = users.count();
        String ok = "new-signup@example.test";
        for (String[] bad : new String[][]{
                {null, ok, "password1", "이름"}, {"  ", ok, "password1", "이름"}, {"가".repeat(31), ok, "password1", "이름"},
                {"민지", null, "password1", "이메일"}, {"민지", "", "password1", "이메일"}, {"민지", "minji", "password1", "이메일"},
                {"민지", "a b@example.test", "password1", "이메일"}, {"민지", "a".repeat(250) + "@example.test", "password1", "이메일"},
                {"민지", ok, null, "8자"}, {"민지", ok, "short", "8자"}, {"민지", ok, "        ", "8자"}, {"민지", ok, "가".repeat(25), "너무 깁니다"},
                {"민지", " Signup-Member@Example.test ", "password1", "이미 존재"}}) {
            signup(bad[0], bad[1], bad[2]).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString(bad[3])));
        }
        assertThat(users.count()).isEqualTo(before);
    }

    @Test
    void emailIgnoresCaseAndSurroundingSpaces() throws Exception {
        signup(" 민지 ", " Minji.Signup@Example.test ", "password1").andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("민지")).andExpect(jsonPath("$.email").value("minji.signup@example.test"));
        // 비밀번호가 맞은 뒤에만 나오는 안내 → 같은 회원으로 찾았다는 뜻
        login("MINJI.signup@example.test ", "password1").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("승인 대기")));
        login("Signup-Member@example.test", "right-password").andExpect(status().isOk());
    }

    @Test
    void loginTellsWhyItFailed() throws Exception {
        for (String email : new String[]{null, "nobody@example.test", "a".repeat(5000), "signup-member@example.test"}) {
            login(email, "wrong").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("이메일 또는 비밀번호가 올바르지 않습니다."));
        }
        for (int i = 0; i < 5; i++) login("limited@example.test", "wrong").andExpect(status().isBadRequest());
        login("limited@example.test", "wrong").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(containsString("초 후 다시 시도")));
    }

    @Test
    void everyAdminHearsOfASignupUntilItIsHandled() throws Exception {
        signup("민지", "bell-signup@example.test", "password1").andExpect(status().isCreated());
        Long applicant = users.findByEmail("bell-signup@example.test").orElseThrow().getId();
        as(admin, "ADMIN", get("/api/me/notifications")).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].type").value("SIGNUP_REQUEST"))
                .andExpect(jsonPath("$.content[0].actorName").value("민지"))
                .andExpect(jsonPath("$.content[0].targetPath").value("/admin/users"));
        as(member, "USER", get("/api/me/notifications")).andExpect(jsonPath("$.content.length()").value(0));

        as(member, "USER", post("/api/admin/users/" + applicant + "/approve")).andExpect(status().isForbidden());
        as(admin, "ADMIN", post("/api/admin/users/" + applicant + "/approve")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        as(admin, "ADMIN", get("/api/me/notifications/unread-count")).andExpect(jsonPath("$.count").value(0));
        login("bell-signup@example.test", "password1").andExpect(status().isOk());
    }

    @Test
    void invalidInputComesBackAsKoreanText() throws Exception {
        String tags = "\"t\",".repeat(13);
        as(member, "USER", post("/api/me/notes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"제목\",\"topic\":\"주제\",\"body\":\" \",\"tags\":[" + tags.substring(0, tags.length() - 1) + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("내용을 입력하세요. 태그는 12개까지 넣을 수 있습니다."));
        as(member, "USER", post("/api/me/notes").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("입력한 내용을 확인해 주세요."));
        mvc.perform(get("/api/posts/abc")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("입력한 내용을 확인해 주세요."));
        mvc.perform(get("/api/shared-notes/999999")).andExpect(status().isNotFound()).andExpect(content().json("{}"));
    }

    private ResultActions signup(String name, String email, String password) throws Exception {
        return mvc.perform(post("/api/users/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":" + quote(name) + ",\"email\":" + quote(email) + ",\"password\":" + quote(password) + "}"));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":" + quote(email) + ",\"password\":" + quote(password) + "}"));
    }

    private ResultActions as(User user, String role, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + jwt.createToken(user.getId(), user.getEmail(), role)));
    }

    private static String quote(String value) { return value == null ? "null" : "\"" + value + "\""; }
}
