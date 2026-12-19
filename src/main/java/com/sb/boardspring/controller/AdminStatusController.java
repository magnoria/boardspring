package com.sb.boardspring.controller;

import com.sb.boardspring.dto.ServerStatusResponse;
import com.sb.boardspring.service.ServerStatusService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 서버 상태 — /api/admin/** 라서 ROLE_ADMIN 만 (보기는 활동 기록에 남기지 않음)
@RestController
@RequestMapping("/api/admin/status")
public class AdminStatusController {

    private final ServerStatusService serverStatusService;

    public AdminStatusController(ServerStatusService serverStatusService) {
        this.serverStatusService = serverStatusService;
    }

    // GET /api/admin/status
    @GetMapping
    public ResponseEntity<ServerStatusResponse> status() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(serverStatusService.status());
    }
}
