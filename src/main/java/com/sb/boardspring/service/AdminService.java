package com.sb.boardspring.service;

import com.sb.boardspring.dto.AdminUserResponse;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.entity.UserStatus;
import com.sb.boardspring.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// 관리자 기능: 회원 목록 보기, 승인, 거절
// (관리자인지 확인은 SecurityConfig 의 hasRole("ADMIN") 이 컨트롤러 앞에서 이미 함)
@Service
public class AdminService {

    private final UserRepository userRepository;
    private final ActivityLogService activityLog;
    private final NotificationService notifications;

    public AdminService(UserRepository userRepository, ActivityLogService activityLog, NotificationService notifications) {
        this.userRepository = userRepository;
        this.activityLog = activityLog;
        this.notifications = notifications;
    }

    // status 가 없으면 전체, 있으면 그 상태만
    @Transactional(readOnly = true)
    public List<AdminUserResponse> getUsers(UserStatus status) {
        List<User> users = (status == null)
                ? userRepository.findAllByOrderByIdDesc()
                : userRepository.findByStatusOrderByIdAsc(status);
        return users.stream().map(AdminUserResponse::new).toList();
    }

    // @Transactional: 메서드가 끝날 때 바뀐 엔티티 값을 DB 에 자동 반영 (save 호출 불필요)
    @Transactional
    public AdminUserResponse approve(Long targetId, Long adminId) {
        User user = findTarget(targetId, adminId);
        user.approve();
        notifications.signupHandled(targetId);
        activityLog.record(ActivityLogService.ADMIN, "USER_APPROVE", adminId, "USER", targetId,
                user.getName() + " (" + user.getEmail() + ") 승인");
        return new AdminUserResponse(user);
    }

    @Transactional
    public AdminUserResponse reject(Long targetId, Long adminId) {
        User user = findTarget(targetId, adminId);
        user.reject();
        notifications.signupHandled(targetId);
        activityLog.record(ActivityLogService.ADMIN, "USER_REJECT", adminId, "USER", targetId,
                user.getName() + " (" + user.getEmail() + ") 거절");
        return new AdminUserResponse(user);
    }

    private User findTarget(Long targetId, Long adminId) {
        if (targetId.equals(adminId)) {
            throw new IllegalArgumentException("자기 자신의 상태는 바꿀 수 없습니다.");
        }
        return userRepository.findById(targetId)
                .orElseThrow(() -> new IllegalArgumentException("해당 회원을 찾을 수 없습니다."));
    }
}
