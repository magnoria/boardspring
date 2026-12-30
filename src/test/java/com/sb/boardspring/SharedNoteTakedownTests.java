package com.sb.boardspring;

import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.repository.MemberNoteRepository;
import com.sb.boardspring.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// 활동 기록은 별도 트랜잭션으로 저장되므로 롤백하지 않고 끝에 직접 지운다
@SpringBootTest
@AutoConfigureMockMvc
class SharedNoteTakedownTests {
    @Autowired MockMvc mvc;
    @Autowired JwtUtil jwt;
    @Autowired UserRepository users;
    @Autowired MemberNoteRepository notes;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;

    User owner, admin, reader;
    Long note;

    @BeforeEach
    void setUp() {
        owner = member("takedown-owner@example.test");
        admin = member("takedown-admin@example.test");
        reader = member("takedown-reader@example.test");
        jdbc.update("update users set role = 'ADMIN' where id = ?", admin.getId());
        MemberNote saved = new MemberNote(owner, "공유한 노트", "시험", "본문", List.of("태그"));
        saved.setShared(true);
        note = notes.save(saved).getId();
    }

    User member(String email) {
        User user = new User("민지", email, "unused");
        user.approve();
        return users.save(user);
    }

    @AfterEach
    void clean() {
        for (String table : List.of("member_note_tags", "member_note_comments", "saved_shared_notes"))
            jdbc.update("delete from " + table + " where note_id = ?", note);
        jdbc.update("delete from member_notes where id = ?", note);
        for (User user : List.of(owner, admin, reader)) {
            jdbc.update("delete from notifications where recipient_id = ?", user.getId());
            jdbc.update("delete from activity_logs where actor_id = ?", user.getId());
            jdbc.update("delete from users where id = ?", user.getId());
        }
    }

    ResultActions as(User user, String role, MockHttpServletRequestBuilder request, String json) throws Exception {
        request.header("Authorization", "Bearer " + jwt.createToken(user.getId(), user.getEmail(), role));
        return mvc.perform(json == null ? request : request.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    ResultActions takeDown(User user, String role, String reason) throws Exception {
        return as(user, role, put("/api/admin/shared-notes/" + note + "/block"), "{\"reason\":\"" + reason + "\"}");
    }

    ResultActions share(boolean shared) throws Exception {
        return as(owner, "USER", put("/api/me/notes/" + note + "/sharing"), "{\"shared\":" + shared + "}");
    }

    List<String> bell() {
        return jdbc.queryForList("select type || '|' || detail from notifications where recipient_id = ? and type <> 'SHARED_NOTE_COMMENT'", String.class, owner.getId());
    }

    @Test
    void hidesTheNoteEverywhereAndKeepsItForTheOwner() throws Exception {
        String at = "/api/shared-notes/" + note;
        as(reader, "USER", put("/api/me/saved-notes/" + note), null).andExpect(status().isNoContent());
        as(reader, "USER", post(at + "/comments"), "{\"content\":\"댓글\"}").andExpect(status().isCreated());

        takeDown(admin, "ADMIN", " 개인정보가  있음 ").andExpect(status().isNoContent());
        mvc.perform(get(at)).andExpect(status().isNotFound());
        mvc.perform(get(at + "/comments")).andExpect(status().isNotFound());
        mvc.perform(get("/api/shared-notes")).andExpect(jsonPath("$[?(@.id == " + note + ")]").isEmpty());
        as(reader, "USER", get("/api/me/saved-notes"), null).andExpect(jsonPath("$").isEmpty());
        as(reader, "USER", post(at + "/comments"), "{\"content\":\"댓글\"}").andExpect(status().isNotFound());

        // 주인은 읽고 고칠 수 있지만, 고쳐도 다시 공유할 수는 없다
        as(owner, "USER", get("/api/me/notes/" + note), null).andExpect(jsonPath("$.body").value("본문"))
                .andExpect(jsonPath("$.shared").value(false)).andExpect(jsonPath("$.blockReason").value("개인정보가 있음"));
        as(owner, "USER", put("/api/me/notes/" + note), "{\"title\":\"고친 노트\",\"topic\":\"시험\",\"body\":\"고침\",\"tags\":[]}")
                .andExpect(status().isOk());
        share(true).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("개인정보가 있음")));
        share(false).andExpect(status().isOk()).andExpect(jsonPath("$.blockReason").value("개인정보가 있음"));
        mvc.perform(get(at)).andExpect(status().isNotFound());
        assertThat(bell()).containsExactly("SHARED_NOTE_TAKEN_DOWN|공유한 노트 · 이유: 개인정보가 있음");
        as(owner, "USER", get("/api/me/notifications"), null)
                .andExpect(jsonPath("$.content[0].targetPath").value("/me/notes?note=" + note));
    }

    @Test
    void allowingDoesNotPublishUntilTheOwnerSharesAgain() throws Exception {
        String block = "/api/admin/shared-notes/" + note + "/block";
        as(admin, "ADMIN", delete(block), null).andExpect(status().isNotFound());
        takeDown(admin, "ADMIN", "첫 이유").andExpect(status().isNoContent());
        takeDown(admin, "ADMIN", "두 번 누름").andExpect(status().isNotFound());
        // 내린 뒤 주인이 비공개로 바꾼 제목은 관리자에게 보이지 않는다
        as(owner, "USER", put("/api/me/notes/" + note), "{\"title\":\"나만의 제목\",\"topic\":\"시험\",\"body\":\"고침\",\"tags\":[]}")
                .andExpect(status().isOk());
        as(admin, "ADMIN", get("/api/admin/shared-notes/blocked"), null)
                .andExpect(jsonPath("$[?(@.id == " + note + ")].reason").value("첫 이유"))
                .andExpect(jsonPath("$[?(@.id == " + note + ")].title").value("공유한 노트"));

        as(admin, "ADMIN", delete(block), null).andExpect(status().isNoContent());
        as(admin, "ADMIN", get("/api/admin/shared-notes/blocked"), null).andExpect(jsonPath("$[?(@.id == " + note + ")]").isEmpty());
        mvc.perform(get("/api/shared-notes/" + note)).andExpect(status().isNotFound());
        assertThat(bell()).containsExactly("SHARED_NOTE_ALLOWED|나만의 제목");
        share(true).andExpect(status().isOk());
        mvc.perform(get("/api/shared-notes/" + note)).andExpect(status().isOk());

        // 다시 내려도 알림이 겹치지 않는다
        takeDown(admin, "ADMIN", "둘째 이유").andExpect(status().isNoContent());
        assertThat(bell()).containsExactly("SHARED_NOTE_TAKEN_DOWN|나만의 제목 · 이유: 둘째 이유");
        assertThat(jdbc.queryForList("select action from activity_logs where actor_id = ? order by id", String.class, admin.getId()))
                .containsExactly("NOTE_TAKE_DOWN", "NOTE_ALLOW", "NOTE_TAKE_DOWN");
        assertThat(jdbc.queryForObject("select detail from activity_logs where actor_id = ? and action = 'NOTE_ALLOW'", String.class, admin.getId()))
                .isEqualTo("공유한 노트");
    }

    @Test
    void onlyCurrentAdminsWithAReasonCanTakeDown() throws Exception {
        mvc.perform(put("/api/admin/shared-notes/" + note + "/block").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
                .andExpect(status().is4xxClientError());
        takeDown(owner, "USER", "x").andExpect(status().isForbidden());
        takeDown(reader, "ADMIN", "x").andExpect(status().isForbidden());   // 토큰만 관리자
        for (String role : List.of("USER", "ADMIN"))
            as(reader, role, get("/api/admin/shared-notes/blocked"), null).andExpect(status().isForbidden());
        takeDown(admin, "ADMIN", " ").andExpect(status().isBadRequest());
        takeDown(admin, "ADMIN", "가".repeat(101)).andExpect(status().isBadRequest());
        // 공유하지 않은 노트는 관리자도 건드릴 수 없다
        share(false).andExpect(status().isOk());
        takeDown(admin, "ADMIN", "x").andExpect(status().isNotFound());
        assertThat(bell()).isEmpty();
    }

    @Test
    void editingAtTheSameTimeDoesNotUndoTheTakedown() {
        tx.executeWithoutResult(status -> {
            MemberNote editing = notes.findById(note).orElseThrow();
            // 주인이 노트를 읽어 고치는 사이에 관리자가 내렸다
            Thread other = new Thread(() -> jdbc.update(
                    "update member_notes set shared = false, blocked_at = now(), block_reason = 'x' where id = ?", note));
            other.start();
            try { other.join(5000); } catch (InterruptedException e) { throw new IllegalStateException(e); }
            editing.revise("고친 제목", "시험", "고침", List.of());
        });
        MemberNote after = notes.findById(note).orElseThrow();
        assertThat(after.getTitle()).isEqualTo("고친 제목");
        assertThat(after.isShared()).isFalse();
        assertThat(after.isBlocked()).isTrue();
    }
}
