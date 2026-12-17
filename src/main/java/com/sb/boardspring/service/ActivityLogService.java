package com.sb.boardspring.service;

import com.sb.boardspring.dto.ActivityLogResponse;
import com.sb.boardspring.entity.ActivityLog;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.ActivityLogRepository;
import com.sb.boardspring.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.Set;

// 활동 기록 남기기·보기
//  - 기록은 "별도 트랜잭션"으로 저장: 로그인 실패처럼 본 작업이 예외로 끝나도 기록은 남고,
//    기록 저장이 실패해도 본 작업(글쓰기 등)은 망가지지 않게 (실패는 서버 로그에 경고만)
@Service
public class ActivityLogService {

    public static final String USER = "USER";
    public static final String ADMIN = "ADMIN";

    private static final Logger log = LoggerFactory.getLogger(ActivityLogService.class);
    private static final Set<String> CATEGORIES = Set.of(USER, ADMIN);

    private final ActivityLogRepository logRepository;
    private final UserRepository userRepository;
    private final TransactionTemplate newTx;

    // 기록 보관 기간 (일). 지난 기록은 매일 03:30 에 지움
    @Value("${activity.retention-days:180}")
    private int retentionDays;

    public ActivityLogService(ActivityLogRepository logRepository, UserRepository userRepository,
                              PlatformTransactionManager txManager) {
        this.logRepository = logRepository;
        this.userRepository = userRepository;
        this.newTx = new TransactionTemplate(txManager);
        this.newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // 누가 했는지 아는 경우 (이름은 지금 DB 의 이름을 복사해 둠)
    public void record(String category, String action, Long actorId, String targetType, Long targetId, String detail) {
        write(category, action, actorId, null, targetType, targetId, detail);
    }

    // 로그인 실패처럼 누군지 모르는 경우
    public void recordAnonymous(String category, String action, String detail) {
        write(category, action, null, null, null, null, detail);
    }

    private void write(String category, String action, Long actorId, String actorName,
                       String targetType, Long targetId, String detail) {
        String ip = clientIp();
        try {
            newTx.executeWithoutResult(status -> {
                String name = actorName;
                if (name == null && actorId != null) {
                    name = userRepository.findById(actorId).map(User::getName).orElse(null);
                }
                logRepository.save(new ActivityLog(category, action, actorId, cut(name, 100),
                        targetType, targetId, cut(detail, 500), ip));
            });
        } catch (Exception e) {
            log.warn("활동 기록 저장 실패: {} {} ({})", category, action, e.getMessage());
        }
    }

    // GET /api/admin/activity — 분류(USER/ADMIN) 필수, 종류·이름은 있을 때만 조건으로
    @Transactional(readOnly = true)
    public Page<ActivityLogResponse> search(String category, String action, String name, int page, int size) {
        if (!CATEGORIES.contains(category)) {
            throw new IllegalArgumentException("분류는 USER 또는 ADMIN 이어야 합니다.");
        }
        Specification<ActivityLog> spec = (root, q, cb) -> cb.equal(root.get("category"), category);
        if (action != null && !action.isBlank()) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("action"), action.trim()));
        }
        if (name != null && !name.isBlank()) {
            String like = "%" + name.trim().toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((root, q, cb) -> cb.like(cb.lower(root.get("actorName")), like, '\\'));
        }
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "id"));
        return logRepository.findAll(spec, pageable).map(ActivityLogResponse::from);
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void deleteOld() {
        int n = logRepository.deleteOlderThan(LocalDateTime.now().minusDays(retentionDays));
        if (n > 0) {
            log.info("{}일 지난 활동 기록 {}건 삭제", retentionDays, n);
        }
    }

    // 요청한 사람의 IP — 앞단(Vercel·nginx)이 붙여 준 X-Forwarded-For 의 첫 값.
    // 이 머리글은 요청하는 쪽이 꾸며 넣을 수도 있으므로 "참고용"이다 (설명서 23장)
    private static String clientIp() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return null;
        }
        HttpServletRequest req = attrs.getRequest();
        String forwarded = req.getHeader("X-Forwarded-For");
        String ip = (forwarded != null && !forwarded.isBlank()) ? forwarded.split(",")[0].trim() : req.getRemoteAddr();
        return cut(ip, 64);
    }

    private static String cut(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
