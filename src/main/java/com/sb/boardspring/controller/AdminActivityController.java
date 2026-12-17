package com.sb.boardspring.controller;

import com.sb.boardspring.dto.ActivityLogResponse;
import com.sb.boardspring.service.ActivityLogService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// 활동 기록 보기 — /api/admin/** 라서 ROLE_ADMIN 만 (보기 자체는 기록하지 않음)
@RestController
@RequestMapping("/api/admin/activity")
public class AdminActivityController {

    private final ActivityLogService activityLogService;

    public AdminActivityController(ActivityLogService activityLogService) {
        this.activityLogService = activityLogService;
    }

    // GET /api/admin/activity?category=USER&action=LOGIN&name=홍&page=0&size=30
    @GetMapping
    public ResponseEntity<Page<ActivityLogResponse>> search(@RequestParam(defaultValue = "USER") String category,
                                                            @RequestParam(required = false) String action,
                                                            @RequestParam(required = false) String name,
                                                            @RequestParam(defaultValue = "0") int page,
                                                            @RequestParam(defaultValue = "30") int size) {
        return ResponseEntity.ok(activityLogService.search(category, action, name, page, size));
    }
}
