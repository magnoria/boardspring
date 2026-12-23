package com.sb.boardspring;

import com.sb.boardspring.entity.Meetup;
import com.sb.boardspring.entity.MeetupAttendance;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.exception.ForbiddenException;
import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.repository.MeetupAttendanceRepository;
import com.sb.boardspring.repository.MeetupRepository;
import com.sb.boardspring.repository.UserRepository;
import com.sb.boardspring.service.MeetupPhotoStorage;
import com.sb.boardspring.service.MeetupService;
import com.sb.boardspring.service.MeetupService.Draft;
import com.sb.boardspring.service.MeetupService.Summary;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "files.dir=./build/test-files")
@AutoConfigureMockMvc
@Transactional
class MeetupFlowTests {
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};

    @Autowired MeetupService service;
    @Autowired MeetupRepository meetups;
    @Autowired MeetupAttendanceRepository attendances;
    @Autowired UserRepository users;
    @Autowired EntityManager em;
    @Autowired Clock clock;
    @Autowired MockMvc mvc;
    @Autowired JwtUtil jwt;

    User host, guest, stranger;
    LocalDateTime now;

    @BeforeEach
    void setUp() {
        host = member("host");
        guest = member("guest");
        stranger = member("stranger");
        now = LocalDateTime.now(clock);
    }

    @Test
    void planBecomesARecordTheDayAfterItsDate() {
        LocalDate today = now.toLocalDate();
        Meetup lateYesterday = saved(today.atStartOfDay().minusMinutes(1));
        Meetup earlyToday = saved(today.atStartOfDay());

        assertThat(service.list(host.getId(), true, null, 0, 50).items()).extracting(Summary::id)
                .contains(lateYesterday.getId()).doesNotContain(earlyToday.getId());
        assertThat(service.list(host.getId(), false, null, 0, 50).items()).extracting(Summary::id)
                .contains(earlyToday.getId()).doesNotContain(lateYesterday.getId());
        assertThat(service.read(lateYesterday.getId(), host.getId()).past()).isTrue();
        assertThat(service.read(earlyToday.getId(), host.getId()).past()).isFalse();
    }

    @Test
    void membersAnswerUntilTheDateAndTheListCountsThem() {
        Long id = service.create(draft(now.plusDays(3)), host.getId()).id();
        service.attend(id, false, guest.getId());
        assertThat(service.attend(id, true, guest.getId()).attendees()).hasSize(2);
        assertThat(service.attend(id, false, stranger.getId()).myGoing()).isFalse();
        em.flush();

        Summary row = service.list(guest.getId(), false, YearMonth.from(now.plusDays(3)), 0, 50).items().stream()
                .filter(item -> item.id().equals(id)).findFirst().orElseThrow();
        assertThat(row.goingCount()).isEqualTo(2);
        assertThat(row.myGoing()).isTrue();
        assertThat(service.list(guest.getId(), false, YearMonth.from(now.plusMonths(4)), 0, 50).items())
                .extracting(Summary::id).doesNotContain(id);
        assertThatThrownBy(() -> service.attend(id, false, host.getId())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aRecordIsLockedButAttendeesAddPhotosAndReviews() {
        Long id = saved(now.minusDays(2)).getId();

        assertThatThrownBy(() -> service.update(id, draft(now.plusDays(1)), host.getId())).hasMessageContaining("기록이 된");
        assertThatThrownBy(() -> service.attend(id, true, stranger.getId())).hasMessageContaining("기록이 된");
        assertThat(service.addPhoto(id, JPEG, guest.getId()).photos()).hasSize(1);
        service.review(id, "좋았다", guest.getId());
        assertThat(service.review(id, " 정말 좋았다 ", guest.getId()).reviews())
                .singleElement().satisfies(r -> assertThat(r.content()).isEqualTo("정말 좋았다"));
        assertThatThrownBy(() -> service.addPhoto(id, JPEG, stranger.getId())).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.review(id, "안 갔음", stranger.getId())).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.deleteReview(id, guest.getId(), host.getId())).isInstanceOf(ForbiddenException.class);
        assertThat(service.deleteReview(id, guest.getId(), guest.getId()).reviews()).isEmpty();
    }

    @Test
    void beforeItStartsOnlyTheCreatorAddsPhotosOrEdits() {
        Long id = service.create(draft(now.plusDays(1)), host.getId()).id();
        service.attend(id, true, guest.getId());

        assertThat(service.addPhoto(id, JPEG, host.getId()).photos()).hasSize(1);
        assertThatThrownBy(() -> service.addPhoto(id, JPEG, guest.getId())).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.review(id, "아직", host.getId())).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.update(id, draft(now.plusDays(2)), guest.getId())).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.delete(id, guest.getId())).isInstanceOf(ForbiddenException.class);
        assertThat(service.update(id, draft(now.plusDays(9)), host.getId()).startsAt().toLocalDate())
                .isEqualTo(now.plusDays(9).toLocalDate());
    }

    @Test
    void rejectsPastDatesEmptyFieldsAndFilesThatAreNotPhotos() {
        assertThatThrownBy(() -> service.create(draft(now.minusMinutes(5)), host.getId())).hasMessageContaining("뒤의 날짜");
        assertThatThrownBy(() -> service.create(new Draft("제목", "  ", null, now.plusDays(1)), host.getId())).hasMessageContaining("장소");
        assertThatThrownBy(() -> service.create(new Draft("제목", "장소", null, null), host.getId())).hasMessageContaining("날짜");
        Long id = service.create(draft(now.plusDays(1)), host.getId()).id();
        assertThatThrownBy(() -> service.addPhoto(id, "<svg onload=alert(1)>".getBytes(), host.getId())).hasMessageContaining("JPG");
        assertThatThrownBy(() -> service.addPhoto(id, new byte[0], host.getId())).hasMessageContaining("JPG");
    }

    @Test
    void demoAccountAndUnapprovedMembersCannotSeeAnything() {
        Long id = service.create(draft(now.plusDays(1)), host.getId()).id();
        Long photoId = service.addPhoto(id, JPEG, host.getId()).photos().get(0).id();
        User demo = users.findByEmail("demo@boardspring.demo").orElseThrow();
        User pending = users.save(new User("대기", "meetup-pending@example.test", "unused"));

        for (Long outsider : new Long[]{demo.getId(), pending.getId()}) {
            assertThatThrownBy(() -> service.list(outsider, false, null, 0, 12)).isInstanceOf(ForbiddenException.class);
            assertThatThrownBy(() -> service.read(id, outsider)).isInstanceOf(ForbiddenException.class);
            assertThatThrownBy(() -> service.photo(id, photoId, outsider)).isInstanceOf(ForbiddenException.class);
            assertThatThrownBy(() -> service.create(draft(now.plusDays(1)), outsider)).isInstanceOf(ForbiddenException.class);
        }
    }

    @Test
    void photoOfAnotherMeetupIsNotFoundAndRollbackRemovesTheFile() {
        Long id = service.create(draft(now.plusDays(1)), host.getId()).id();
        Long other = service.create(draft(now.plusDays(1)), host.getId()).id();
        Long photoId = service.addPhoto(id, JPEG, host.getId()).photos().get(0).id();
        assertThatThrownBy(() -> service.photo(other, photoId, host.getId())).isInstanceOf(ResponseStatusException.class);

        Path file = service.photo(id, photoId, host.getId()).path();
        assertThat(file).exists();
        TestTransaction.end();   // 되돌리기
        assertThat(Files.exists(file)).isFalse();
    }

    @Test
    void deletingAMeetupRemovesEverythingUnderIt() {
        Long id = saved(now.minusDays(2)).getId();
        service.addPhoto(id, JPEG, guest.getId());
        service.review(id, "후기", guest.getId());
        service.delete(id, host.getId());
        assertThat(meetups.findById(id)).isEmpty();
        assertThat(attendances.findByMeetupIdOrderByIdAsc(id)).isEmpty();
    }

    @Test
    void worksOverHttpAndNeedsALogin() throws Exception {
        String auth = "Bearer " + jwt.createToken(host.getId(), host.getEmail(), "USER");
        String startsAt = now.plusDays(1).toLocalDate() + "T18:30";
        String body = mvc.perform(post("/api/meetups").header("Authorization", auth).contentType("application/json")
                        .content("{\"title\":\"저녁\",\"place\":\"서울역\",\"startsAt\":\"" + startsAt + "\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.startsAt").value(startsAt + ":00"))
                .andReturn().getResponse().getContentAsString();
        Number id = com.jayway.jsonpath.JsonPath.read(body, "$.id");
        String photos = mvc.perform(multipart("/api/meetups/" + id + "/photos")
                        .file(new MockMultipartFile("file", "x.html", "text/html", JPEG)).header("Authorization", auth))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number photoId = com.jayway.jsonpath.JsonPath.read(photos, "$.photos[0].id");

        String photoUrl = "/api/meetups/" + id + "/photos/" + photoId;
        mvc.perform(get(photoUrl).header("Authorization", auth)).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(JPEG));
        mvc.perform(get("/api/meetups?past=false&month=" + startsAt.substring(0, 7)).header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].photoCount").value(1));
        mvc.perform(get(photoUrl)).andExpect(status().isForbidden());
        mvc.perform(get("/api/meetups")).andExpect(status().isForbidden());
    }

    @Test
    void detectsPhotoTypeByContent() {
        assertThat(MeetupPhotoStorage.detectType(JPEG)).isEqualTo("image/jpeg");
        assertThat(MeetupPhotoStorage.detectType("RIFF1234WEBPVP8 ".getBytes())).isEqualTo("image/webp");
        assertThat(MeetupPhotoStorage.detectType("GIF89a".getBytes())).isNull();
    }

    // 지난 날짜로는 만들 수 없으므로 저장소로 직접 넣는다. host 와 guest 가 참석
    private Meetup saved(LocalDateTime startsAt) {
        Meetup meetup = meetups.save(new Meetup(host, "모임", "서울역", null, startsAt));
        attendances.save(new MeetupAttendance(meetup, host, true));
        attendances.save(new MeetupAttendance(meetup, guest, true));
        return meetup;
    }

    private Draft draft(LocalDateTime startsAt) { return new Draft("모임", "서울역", "점심", startsAt); }

    private User member(String name) {
        User user = new User(name, "meetup-" + name + "@example.test", "unused");
        user.approve();
        return users.save(user);
    }
}
