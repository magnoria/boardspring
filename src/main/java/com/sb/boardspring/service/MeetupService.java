package com.sb.boardspring.service;

import com.sb.boardspring.entity.*;
import com.sb.boardspring.exception.ForbiddenException;
import com.sb.boardspring.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;

// 회원끼리 정하는 일정과 지난 기록
//  - 승인된 회원은 모두 보고 참석할 수 있음. 체험 계정은 누구나 들어올 수 있으므로 막음
//  - 날짜가 지나면 기록: 일정 내용과 참석은 잠기고, 참석한 회원이 사진·후기를 더함
//  - 사진·후기는 모임이 시작된 뒤부터 더할 수 있음 (당일 저녁에 바로 올릴 수 있게)
@Service
@RequiredArgsConstructor
public class MeetupService {
    public static final int MAX_PHOTOS = 30;
    private static final int MAX_CALENDAR = 500;
    public static final int MAX_PHOTO_BYTES = 8 * 1024 * 1024;   // nginx 의 요청 제한 10MB 보다 작게
    private static final LocalDateTime FAR_PAST = LocalDate.of(1, 1, 1).atStartOfDay();
    private static final LocalDateTime FAR_FUTURE = LocalDate.of(9999, 1, 1).atStartOfDay();

    private final MeetupRepository meetups;
    private final MeetupAttendanceRepository attendances;
    private final MeetupPhotoRepository photos;
    private final MeetupReviewRepository reviews;
    private final UserRepository users;
    private final MeetupPhotoStorage storage;
    private final ActivityLogService activityLog;
    private final NotificationService notifications;
    private final Clock clock;

    @Value("${demo.email:demo@boardspring.demo}")
    private String demoEmail;

    public record Draft(String title, String place, String description, LocalDateTime startsAt) {}
    public record Summary(Long id, String title, String place, LocalDateTime startsAt, String creatorName, boolean past,
                          long goingCount, long photoCount, Long coverPhotoId, Boolean myGoing) {}
    public record CalendarItem(Long id, String title, String place, LocalDateTime startsAt, boolean past, Boolean myGoing) {}
    public record PageOf(List<Summary> items, int page, int totalPages) {}
    public record Attendee(Long userId, String name, boolean going) {}
    public record Photo(Long id, String uploaderName, boolean canDelete) {}
    public record Review(Long userId, String name, String content, boolean canDelete) {}
    public record Detail(Long id, String title, String place, String description, LocalDateTime startsAt,
                         Long creatorId, String creatorName, boolean past, Boolean myGoing,
                         boolean canEdit, boolean canDelete, boolean canAttend, boolean canAddPhoto, boolean canReview,
                         List<Attendee> attendees, List<Photo> photos, List<Review> reviews) {}
    public record PhotoFile(Path path, String contentType) {}

    // past=false: 오늘부터 앞으로 (가까운 순), past=true: 어제까지 (최근 순). month 는 있을 때만
    @Transactional(readOnly = true)
    public PageOf list(Long userId, boolean past, YearMonth month, int page, int size) {
        member(userId);
        LocalDateTime today = LocalDate.now(clock).atStartOfDay();
        LocalDateTime from = past ? FAR_PAST : today;
        LocalDateTime to = past ? today : FAR_FUTURE;
        if (month != null) {
            LocalDateTime monthStart = month.atDay(1).atStartOfDay();
            LocalDateTime monthEnd = month.plusMonths(1).atDay(1).atStartOfDay();
            if (monthStart.isAfter(from)) from = monthStart;
            if (monthEnd.isBefore(to)) to = monthEnd;
        }
        Sort sort = Sort.by(past ? Sort.Direction.DESC : Sort.Direction.ASC, "startsAt", "id");
        Page<Meetup> found = meetups.findBetween(from, to,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50), sort));

        List<Long> ids = found.map(Meetup::getId).getContent();
        Map<Long, Long> going = new HashMap<>();
        Map<Long, Object[]> photoInfo = new HashMap<>();
        Map<Long, Boolean> mine = new HashMap<>();
        if (!ids.isEmpty()) {
            attendances.countGoing(ids).forEach(row -> going.put((Long) row[0], (Long) row[1]));
            photos.summarize(ids).forEach(row -> photoInfo.put((Long) row[0], row));
            attendances.findMine(userId, ids).forEach(row -> mine.put((Long) row[0], (Boolean) row[1]));
        }
        return new PageOf(found.map(m -> {
            Object[] photo = photoInfo.get(m.getId());
            return new Summary(m.getId(), m.getTitle(), m.getPlace(), m.getStartsAt(), m.getCreator().getName(), past,
                    going.getOrDefault(m.getId(), 0L), photo == null ? 0 : (Long) photo[1],
                    photo == null ? null : (Long) photo[2], mine.get(m.getId()));
        }).getContent(), found.getNumber(), found.getTotalPages());
    }

    // 달력: 한 달의 일정과 기록을 날짜 순으로 한 번에
    @Transactional(readOnly = true)
    public List<CalendarItem> calendar(Long userId, YearMonth month) {
        member(userId);
        List<Meetup> found = meetups.findBetween(month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay(),
                PageRequest.of(0, MAX_CALENDAR, Sort.by("startsAt", "id"))).getContent();
        Map<Long, Boolean> mine = new HashMap<>();
        if (!found.isEmpty()) {
            attendances.findMine(userId, found.stream().map(Meetup::getId).toList())
                    .forEach(row -> mine.put((Long) row[0], (Boolean) row[1]));
        }
        return found.stream().map(m -> new CalendarItem(m.getId(), m.getTitle(), m.getPlace(), m.getStartsAt(),
                isPast(m), mine.get(m.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public Detail read(Long id, Long userId) {
        User me = member(userId);
        return detail(meetups.findById(id).orElseThrow(MeetupService::notFound), me);
    }

    @Transactional
    public Detail create(Draft draft, Long userId) {
        User me = member(userId);
        Draft clean = clean(draft);
        requireFuture(clean.startsAt());
        Meetup meetup = meetups.save(new Meetup(me, clean.title(), clean.place(), clean.description(), clean.startsAt()));
        attendances.save(new MeetupAttendance(meetup, me, true));   // 만든 사람은 참석
        activityLog.record(ActivityLogService.USER, "MEETUP_CREATE", userId, "MEETUP", meetup.getId(), clean.title());
        notifications.meetupCreated(meetup, users.findByStatusOrderByIdAsc(UserStatus.APPROVED).stream()
                .filter(user -> !isDemo(user)).toList());
        return detail(meetup, me);
    }

    @Transactional
    public Detail update(Long id, Draft draft, Long userId) {
        User me = member(userId);
        Meetup meetup = lock(id);
        if (!isCreator(meetup, me)) throw new ForbiddenException("일정을 만든 사람만 수정할 수 있습니다.");
        requireNotPast(meetup);
        Draft clean = clean(draft);
        if (!clean.startsAt().equals(meetup.getStartsAt())) requireFuture(clean.startsAt());
        boolean moved = !clean.startsAt().equals(meetup.getStartsAt()) || !clean.place().equals(meetup.getPlace());
        meetup.revise(clean.title(), clean.place(), clean.description(), clean.startsAt());
        // 못 간다고 한 사람도 바뀐 날짜에는 갈 수 있으므로, 답한 사람 모두에게 알린다
        if (moved) notifications.meetupChanged(meetup, attendances.findByMeetupIdOrderByIdAsc(id).stream()
                .map(MeetupAttendance::getUser).toList());
        return detail(meetup, me);
    }

    @Transactional
    public void delete(Long id, Long userId) {
        User me = member(userId);
        Meetup meetup = lock(id);
        if (!isCreator(meetup, me) && !isAdmin(me)) throw new ForbiddenException("일정을 만든 사람만 삭제할 수 있습니다.");
        boolean mine = isCreator(meetup, me);
        String title = meetup.getTitle();
        // 지난 기록을 지울 때는 취소가 아니므로 알리지 않는다
        notifications.meetupDeleted(meetup, me, isPast(meetup) ? List.of()
                : attendances.findByMeetupIdOrderByIdAsc(id).stream().filter(MeetupAttendance::isGoing)
                        .map(MeetupAttendance::getUser).toList());
        photos.findStoredNames(id).forEach(storage::deleteAfterCommit);
        // 로컬 H2 는 ON DELETE CASCADE 가 없으므로 딸린 것부터 코드에서 지운다
        reviews.deleteByMeetupId(id);
        photos.deleteByMeetupId(id);
        attendances.deleteByMeetupId(id);
        meetups.deleteDirectly(id);
        activityLog.record(mine ? ActivityLogService.USER : ActivityLogService.ADMIN,
                "MEETUP_DELETE", userId, "MEETUP", id, title);
    }

    @Transactional
    public Detail attend(Long id, boolean going, Long userId) {
        User me = member(userId);
        Meetup meetup = lock(id);
        requireNotPast(meetup);
        if (isCreator(meetup, me)) throw new IllegalArgumentException("만든 사람은 항상 참석입니다. 못 가면 일정을 수정하거나 삭제해 주세요.");
        attendances.findByMeetupIdAndUserId(id, userId).ifPresentOrElse(mine -> mine.setGoing(going),
                () -> attendances.save(new MeetupAttendance(meetup, me, going)));
        return detail(meetup, me);
    }

    @Transactional
    public Detail addPhoto(Long id, byte[] data, Long userId) {
        User me = member(userId);
        Meetup meetup = lock(id);
        if (!canAddPhoto(meetup, me)) throw new ForbiddenException("사진은 만든 사람이, 모임이 시작된 뒤에는 참석한 회원이 올릴 수 있습니다.");
        if (data.length > MAX_PHOTO_BYTES) throw new IllegalArgumentException("사진은 한 장에 8MB 이하만 올릴 수 있습니다.");
        String type = MeetupPhotoStorage.detectType(data);
        if (type == null) throw new IllegalArgumentException("JPG, PNG, WebP 사진만 올릴 수 있습니다.");
        if (photos.countByMeetupId(id) >= MAX_PHOTOS) throw new IllegalArgumentException("사진은 일정마다 " + MAX_PHOTOS + "장까지 올릴 수 있습니다.");
        photos.save(new MeetupPhoto(meetup, me, storage.save(data), type));
        return detail(meetup, me);
    }

    @Transactional(readOnly = true)
    public PhotoFile photo(Long id, Long photoId, Long userId) {
        member(userId);
        MeetupPhoto photo = photos.findByIdAndMeetupId(photoId, id).orElseThrow(MeetupService::notFound);
        return new PhotoFile(storage.path(photo.getStoredName()), photo.getContentType());
    }

    @Transactional
    public Detail deletePhoto(Long id, Long photoId, Long userId) {
        User me = member(userId);
        Meetup meetup = lock(id);
        MeetupPhoto photo = photos.findByIdAndMeetupId(photoId, id).orElseThrow(MeetupService::notFound);
        if (!canDeletePhoto(meetup, photo, me)) throw new ForbiddenException("올린 사람이나 일정을 만든 사람만 사진을 지울 수 있습니다.");
        storage.deleteAfterCommit(photo.getStoredName());
        photos.delete(photo);
        photos.flush();
        return detail(meetup, me);
    }

    @Transactional
    public Detail review(Long id, String content, Long userId) {
        User me = member(userId);
        Meetup meetup = lock(id);
        if (!canReview(meetup, me)) throw new ForbiddenException("후기는 모임이 시작된 뒤 참석한 회원만 남길 수 있습니다.");
        String clean = text(content, "후기", 300, true);
        reviews.findByMeetupIdAndUserId(id, userId).ifPresentOrElse(mine -> mine.setContent(clean),
                () -> reviews.save(new MeetupReview(meetup, me, clean)));
        return detail(meetup, me);
    }

    @Transactional
    public Detail deleteReview(Long id, Long authorId, Long userId) {
        User me = member(userId);
        Meetup meetup = lock(id);
        if (!authorId.equals(userId) && !isAdmin(me)) throw new ForbiddenException("자기 후기만 지울 수 있습니다.");
        reviews.delete(reviews.findByMeetupIdAndUserId(id, authorId).orElseThrow(MeetupService::notFound));
        reviews.flush();
        return detail(meetup, me);
    }

    private Detail detail(Meetup m, User me) {
        List<MeetupAttendance> answers = attendances.findByMeetupIdOrderByIdAsc(m.getId());
        boolean past = isPast(m);
        boolean creator = isCreator(m, me);
        Boolean mine = answers.stream().filter(a -> a.getUser().getId().equals(me.getId()))
                .map(MeetupAttendance::isGoing).findFirst().orElse(null);
        return new Detail(m.getId(), m.getTitle(), m.getPlace(), m.getDescription(), m.getStartsAt(),
                m.getCreator().getId(), m.getCreator().getName(), past, mine,
                creator && !past, creator || isAdmin(me), !creator && !past, canAddPhoto(m, me), canReview(m, me),
                answers.stream().map(a -> new Attendee(a.getUser().getId(), a.getUser().getName(), a.isGoing())).toList(),
                photos.findByMeetupIdOrderByIdAsc(m.getId()).stream()
                        .map(p -> new Photo(p.getId(), p.getUploader().getName(), canDeletePhoto(m, p, me))).toList(),
                reviews.findByMeetupIdOrderByIdAsc(m.getId()).stream()
                        .map(r -> new Review(r.getUser().getId(), r.getUser().getName(), r.getContent(),
                                r.getUser().getId().equals(me.getId()) || isAdmin(me))).toList());
    }

    // 토큰은 최대 1시간 유효하므로, 그사이 승인이 취소된 회원도 여기서 막는다
    private User member(Long userId) {
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        User user = users.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (user.getStatus() != UserStatus.APPROVED) throw new ForbiddenException("승인된 회원만 볼 수 있습니다.");
        if (isDemo(user))
            throw new ForbiddenException("일정과 사진은 회원끼리만 봅니다. 체험 계정으로는 볼 수 없습니다.");
        return user;
    }

    private boolean isDemo(User user) { return demoEmail.equalsIgnoreCase(user.getEmail()); }

    private Meetup lock(Long id) { return meetups.findByIdForUpdate(id).orElseThrow(MeetupService::notFound); }

    private boolean isPast(Meetup m) { return m.isPast(LocalDate.now(clock)); }

    private static boolean isCreator(Meetup m, User user) { return m.getCreator().getId().equals(user.getId()); }

    private static boolean isAdmin(User user) { return user.getRole() == UserRole.ADMIN; }

    private boolean canReview(Meetup m, User me) {
        return m.isStarted(LocalDateTime.now(clock))
                && attendances.findByMeetupIdAndUserId(m.getId(), me.getId()).map(MeetupAttendance::isGoing).orElse(false);
    }

    private boolean canAddPhoto(Meetup m, User me) { return isCreator(m, me) || canReview(m, me); }

    private static boolean canDeletePhoto(Meetup m, MeetupPhoto photo, User me) {
        return photo.getUploader().getId().equals(me.getId()) || isCreator(m, me) || isAdmin(me);
    }

    private void requireNotPast(Meetup m) {
        if (isPast(m)) throw new IllegalArgumentException("날짜가 지나 기록이 된 일정은 바꿀 수 없습니다.");
    }

    private void requireFuture(LocalDateTime startsAt) {
        if (!startsAt.isAfter(LocalDateTime.now(clock))) throw new IllegalArgumentException("지금보다 뒤의 날짜와 시간을 골라 주세요.");
        if (startsAt.isAfter(LocalDateTime.now(clock).plusYears(5))) throw new IllegalArgumentException("5년 안의 날짜를 골라 주세요.");
    }

    private static Draft clean(Draft d) {
        if (d.startsAt() == null) throw new IllegalArgumentException("날짜와 시간을 골라 주세요.");
        return new Draft(text(d.title(), "제목", 100, true), text(d.place(), "장소", 200, true),
                text(d.description(), "설명", 2000, false), d.startsAt().truncatedTo(ChronoUnit.MINUTES));
    }

    private static String text(String value, String label, int max, boolean required) {
        String clean = value == null ? "" : value.strip();
        if (clean.isEmpty()) {
            if (required) throw new IllegalArgumentException(label + "을(를) 입력하세요.");
            return null;
        }
        if (clean.length() > max) throw new IllegalArgumentException(label + "은(는) " + max + "자 이하로 입력하세요.");
        return clean;
    }

    private static ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND); }
}
