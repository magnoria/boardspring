package com.sb.boardspring.controller;

import com.sb.boardspring.dto.AdminUserResponse;
import com.sb.boardspring.entity.UserStatus;
import com.sb.boardspring.service.AdminService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// 관리자 전용 API — SecurityConfig 에서 /api/admin/** 는 ROLE_ADMIN 만 통과
@RestController
@RequestMapping("/api/admin/users")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    // GET /api/admin/users?status=PENDING  (status 생략 시 전체)
    @GetMapping
    public ResponseEntity<List<AdminUserResponse>> getUsers(@RequestParam(required = false) UserStatus status) {
        return ResponseEntity.ok(adminService.getUsers(status));
    }

    // POST /api/admin/users/{id}/approve
    // @AuthenticationPrincipal: JwtFilter 가 넣어 둔 로그인 사용자 id (토큰의 subject)
    @PostMapping("/{userId}/approve")
    public ResponseEntity<AdminUserResponse> approve(@PathVariable Long userId,
                                                     @AuthenticationPrincipal Long adminId) {
        return ResponseEntity.ok(adminService.approve(userId, adminId));
    }

    // POST /api/admin/users/{id}/reject
    @PostMapping("/{userId}/reject")
    public ResponseEntity<AdminUserResponse> reject(@PathVariable Long userId,
                                                    @AuthenticationPrincipal Long adminId) {
        return ResponseEntity.ok(adminService.reject(userId, adminId));
    }
}
