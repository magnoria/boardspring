package com.sb.boardspring.service;

import com.sb.boardspring.entity.MemberNote;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.entity.UserRole;
import com.sb.boardspring.entity.UserStatus;
import com.sb.boardspring.exception.ForbiddenException;
import com.sb.boardspring.repository.MemberNoteRepository;
import com.sb.boardspring.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

// 관리자가 공유 노트를 내리고, 다시 공유할 수 있게 풀어 준다
//  - 내려도 노트는 지우지 않는다. 주인은 계속 읽고 고칠 수 있고, 공유만 못 한다
//  - 풀어 줘도 저절로 공개되지 않는다. 그사이 주인이 비공개로 고친 내용이 나가면 안 되기 때문
@Service
@RequiredArgsConstructor
public class SharedNoteModerationService {
    private static final int REASON_MAX = 100;

    private final MemberNoteRepository notes;
    private final UserRepository users;
    private final NotificationService notifications;
    private final ActivityLogService activityLog;

    public record Blocked(Long id, String title, String author, String reason, Instant blockedAt) {}

    @Transactional(readOnly = true)
    public List<Blocked> blocked(Long adminId) {
        admin(adminId);
        return notes.findBlocked().stream()
                .map(n -> new Blocked(n.getId(), n.getBlockedTitle(), n.getUser().getName(), n.getBlockReason(), n.getBlockedAt())).toList();
    }

    @Transactional
    public void takeDown(Long adminId, Long noteId, String rawReason) {
        User admin = admin(adminId);
        String reason = rawReason == null ? "" : rawReason.replaceAll("\\s+", " ").strip();
        if (reason.isEmpty() || reason.length() > REASON_MAX)
            throw new IllegalArgumentException("내리는 이유를 1~" + REASON_MAX + "자로 입력하세요.");
        MemberNote note = notes.findLockedById(noteId).filter(MemberNote::isShared)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "공유가 해제되었거나 없는 노트입니다."));
        note.takeDown(reason);
        notifications.sharedNoteTakenDown(note, admin);
        activityLog.record(ActivityLogService.ADMIN, "NOTE_TAKE_DOWN", adminId, "SHARED_NOTE", noteId,
                note.getTitle() + " · 이유: " + reason);
    }

    @Transactional
    public void allow(Long adminId, Long noteId) {
        User admin = admin(adminId);
        MemberNote note = notes.findLockedById(noteId).filter(MemberNote::isBlocked)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "내린 노트가 아니거나 삭제된 노트입니다."));
        String title = note.getBlockedTitle();
        note.allowSharing();
        notifications.sharedNoteAllowed(note, admin);
        activityLog.record(ActivityLogService.ADMIN, "NOTE_ALLOW", adminId, "SHARED_NOTE", noteId, title);
    }

    // 토큰의 관리자 표시는 최대 1시간 옛날 값이므로, 지금도 관리자인지 DB 로 확인한다
    private User admin(Long id) {
        User user = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (user.getStatus() != UserStatus.APPROVED || user.getRole() != UserRole.ADMIN)
            throw new ForbiddenException("관리자만 공유 노트를 관리할 수 있습니다.");
        return user;
    }
}
