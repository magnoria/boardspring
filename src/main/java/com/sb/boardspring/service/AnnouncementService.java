package com.sb.boardspring.service;

import com.sb.boardspring.entity.Announcement;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.entity.UserRole;
import com.sb.boardspring.entity.UserStatus;
import com.sb.boardspring.exception.ForbiddenException;
import com.sb.boardspring.repository.AnnouncementRepository;
import com.sb.boardspring.repository.PushSubscriptionRepository;
import com.sb.boardspring.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// 관리자가 회원에게 직접 보내는 알림. 관리자인지는 SecurityConfig 가 /api/admin/** 앞에서 확인한다
@Service
public class AnnouncementService {
    private static final int TITLE_MAX = 40;
    private static final int BODY_MAX = 150;

    private final AnnouncementRepository announcements;
    private final PushSubscriptionRepository devices;
    private final UserRepository users;
    private final NotificationService notifications;
    private final ActivityLogService activityLog;
    private final String demoEmail;

    public AnnouncementService(AnnouncementRepository announcements, PushSubscriptionRepository devices, UserRepository users,
                               NotificationService notifications, ActivityLogService activityLog,
                               @Value("${demo.email:demo@boardspring.demo}") String demoEmail) {
        this.announcements = announcements;
        this.devices = devices;
        this.users = users;
        this.notifications = notifications;
        this.activityLog = activityLog;
        this.demoEmail = demoEmail;
    }

    public record Recipient(Long id, String name, String email, boolean push) {}
    public record Sent(Long id, String senderName, String title, String body, int recipientCount, Instant createdAt) {
        static Sent from(Announcement a) {
            return new Sent(a.getId(), a.getSenderName(), a.getTitle(), a.getBody(), a.getRecipientCount(), a.getCreatedAt());
        }
    }

    // 보낼 수 있는 회원: 승인된 회원. 체험 계정은 아무나 들어와 읽을 수 있으므로 뺀다
    @Transactional(readOnly = true)
    public List<Recipient> recipients() {
        Set<Long> withPush = devices.findUserIds();
        return members().stream().map(user -> new Recipient(user.getId(), user.getName(), user.getEmail(), withPush.contains(user.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public List<Sent> recent() { return announcements.findTop20ByOrderByIdDesc().stream().map(Sent::from).toList(); }

    // userIds 가 null 이면 전체. 보내는 관리자도 받는다 (잘 갔는지 볼 수 있게)
    @Transactional
    public Sent send(Long adminId, String rawTitle, String rawBody, List<Long> userIds) {
        // 토큰의 관리자 표시는 최대 1시간 옛날 값이다. 되돌릴 수 없는 일이므로 지금도 관리자인지 DB 로 확인한다
        User admin = users.findById(adminId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (admin.getStatus() != UserStatus.APPROVED || admin.getRole() != UserRole.ADMIN)
            throw new ForbiddenException("관리자만 알림을 보낼 수 있습니다.");
        String title = clean(rawTitle, "제목", TITLE_MAX);
        String body = clean(rawBody, "내용", BODY_MAX);
        List<User> targets = members();
        if (userIds != null) {
            Set<Long> chosen = new HashSet<>(userIds);
            targets = targets.stream().filter(user -> chosen.contains(user.getId())).toList();
            if (chosen.isEmpty()) throw new IllegalArgumentException("받을 회원을 고르세요.");
            if (targets.size() != chosen.size())
                throw new IllegalArgumentException("알림을 받을 수 없는 회원이 있습니다. 화면을 새로 고친 뒤 다시 골라 주세요.");
        }
        Announcement saved = announcements.save(new Announcement(admin.getName(), title, body, targets.size()));
        notifications.announced(saved, admin, targets);
        activityLog.record(ActivityLogService.ADMIN, "NOTIFY_SEND", adminId, "ANNOUNCEMENT", saved.getId(),
                (userIds == null ? "전체 " : "고른 회원 ") + targets.size() + "명: " + title);
        return Sent.from(saved);
    }

    private List<User> members() {
        return users.findByStatusOrderByIdAsc(UserStatus.APPROVED).stream()
                .filter(user -> !demoEmail.equalsIgnoreCase(user.getEmail())).toList();
    }

    // 알림 종은 제목과 내용을 줄바꿈으로 나누어 저장하므로, 입력의 줄바꿈은 빈칸으로 바꾼다
    private static String clean(String text, String label, int max) {
        String value = text == null ? "" : text.replaceAll("\\s+", " ").strip();
        if (value.isEmpty() || value.length() > max)
            throw new IllegalArgumentException(label + "은 1~" + max + "자로 입력하세요.");
        return value;
    }
}
