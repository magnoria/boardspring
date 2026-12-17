package com.sb.boardspring.service;

import com.sb.boardspring.dto.NoticeRequest;
import com.sb.boardspring.dto.NoticeResponse;
import com.sb.boardspring.entity.Notice;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.NoticeRepository;
import com.sb.boardspring.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NoticeService {

    private final NoticeRepository noticeRepository;
    private final UserRepository userRepository;
    private final ActivityLogService activityLog;

    public NoticeService(NoticeRepository noticeRepository, UserRepository userRepository,
                         ActivityLogService activityLog) {
        this.noticeRepository = noticeRepository;
        this.userRepository = userRepository;
        this.activityLog = activityLog;
    }

    @Transactional(readOnly = true)
    public List<NoticeResponse> getNotices() {
        return noticeRepository.findAllByOrderByIdDesc().stream().map(NoticeResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public NoticeResponse getNotice(Long id) {
        return NoticeResponse.from(find(id));
    }

    // 아래 셋은 /api/admin/** 로만 들어옴 → 이미 ADMIN 확인됨
    @Transactional
    public NoticeResponse create(NoticeRequest req, Long adminId) {
        validate(req);
        Notice notice = noticeRepository.save(new Notice(req.title().trim(), req.content(), admin(adminId)));
        activityLog.record(ActivityLogService.ADMIN, "NOTICE_CREATE", adminId, "NOTICE", notice.getId(), notice.getTitle());
        return NoticeResponse.from(notice);
    }

    @Transactional
    public NoticeResponse update(Long id, NoticeRequest req, Long adminId) {
        validate(req);
        Notice notice = find(id);
        notice.update(req.title().trim(), req.content(), admin(adminId));
        // @Transactional 안에서 바뀐 값은 끝날 때 자동 저장(dirty checking) → save 불필요
        noticeRepository.flush();
        activityLog.record(ActivityLogService.ADMIN, "NOTICE_UPDATE", adminId, "NOTICE", id, notice.getTitle());
        return NoticeResponse.from(notice);
    }

    @Transactional
    public void delete(Long id, Long adminId) {
        Notice notice = find(id);
        String title = notice.getTitle();
        noticeRepository.delete(notice);
        noticeRepository.flush();
        activityLog.record(ActivityLogService.ADMIN, "NOTICE_DELETE", adminId, "NOTICE", id, title);
    }

    private Notice find(Long id) {
        return noticeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 공지가 존재하지 않습니다."));
    }

    private User admin(Long adminId) {
        return userRepository.findById(adminId)
                .orElseThrow(() -> new IllegalArgumentException("관리자 계정을 찾을 수 없습니다."));
    }

    private void validate(NoticeRequest req) {
        if (req == null || req.title() == null || req.title().isBlank()) {
            throw new IllegalArgumentException("제목을 입력하세요.");
        }
        if (req.title().trim().length() > 200) {
            throw new IllegalArgumentException("제목은 200자 이하로 입력하세요.");
        }
        if (req.content() == null || req.content().isBlank()) {
            throw new IllegalArgumentException("내용을 입력하세요.");
        }
    }
}
