package com.sb.boardspring;

import com.sb.boardspring.controller.UserController;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.UserRepository;
import com.sb.boardspring.service.RefreshTokenService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LogoutFlowTests {
    private static final String COOKIE = "boardspring_refresh";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RefreshTokenService refreshTokens;

    @Test
    void logoutWithOnlyTheCookieRevokesTheRefreshToken() throws Exception {
        User user = approvedUser("logout@example.test");
        String refresh = refreshTokens.issue(user, "USER").refreshToken();

        mvc.perform(post("/api/users/logout").cookie(new Cookie(COOKIE, refresh)))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge(COOKIE, 0));

        assertThat(users.findById(user.getId()).orElseThrow().getRefreshTokenHash()).isNull();
        mvc.perform(post("/api/users/refresh").cookie(new Cookie(COOKIE, refresh)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void oldCookieDoesNotEndAnotherBrowsersLogin() throws Exception {
        User user = approvedUser("logout-shared@example.test");
        String old = refreshTokens.issue(user, "USER").refreshToken();
        String current = refreshTokens.issue(user, "USER").refreshToken();

        mvc.perform(post("/api/users/logout").cookie(new Cookie(COOKIE, old))).andExpect(status().isNoContent());

        mvc.perform(post("/api/users/refresh").cookie(new Cookie(COOKIE, current))).andExpect(status().isOk());
    }

    @Test
    void logoutClearsABrokenCookieButIgnoresARequestWithoutOne() throws Exception {
        mvc.perform(post("/api/users/logout"))
                .andExpect(status().isNoContent()).andExpect(cookie().doesNotExist(COOKIE));
        mvc.perform(post("/api/users/logout").cookie(new Cookie(COOKIE, "broken")))
                .andExpect(status().isNoContent()).andExpect(cookie().maxAge(COOKIE, 0));
    }

    @Test
    void failedRevokeKeepsTheCookieSoLogoutCanBeRetried() {
        RefreshTokenService failing = mock(RefreshTokenService.class);
        doThrow(new DataAccessResourceFailureException("db down")).when(failing).revoke("token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> new UserController(null, failing).logout("token", response))
                .isInstanceOf(DataAccessResourceFailureException.class);

        assertThat(response.getHeader("Set-Cookie")).isNull();
    }

    private User approvedUser(String email) {
        User user = new User("로그아웃 시험", email, "unused");
        user.approve();
        return users.save(user);
    }
}
