package com.sb.boardspring.controller;

import com.sb.boardspring.dto.NoticeRequest;
import com.sb.boardspring.dto.NoticeResponse;
import com.sb.boardspring.service.NoticeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// 공지사항
//  - 읽기: GET /api/notices, /api/notices/{id}       → 누구나 (SecurityConfig permitAll)
//  - 쓰기: /api/admin/notices ...                     → ADMIN 만 (SecurityConfig hasRole)
//  주소를 /api/admin 아래에 두어서, 권한 검사를 기존 관리자 규칙 한 줄로 해결
@RestController
public class NoticeController {

    private final NoticeService noticeService;

    public NoticeController(NoticeService noticeService) {
        this.noticeService = noticeService;
    }

    @GetMapping("/api/notices")
    public List<NoticeResponse> list() {
        return noticeService.getNotices();
    }

    @GetMapping("/api/notices/{id}")
    public NoticeResponse get(@PathVariable Long id) {
        return noticeService.getNotice(id);
    }

    @PostMapping("/api/admin/notices")
    public ResponseEntity<NoticeResponse> create(@RequestBody NoticeRequest request,
                                                 @AuthenticationPrincipal Long adminId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(noticeService.create(request, adminId));
    }

    @PutMapping("/api/admin/notices/{id}")
    public NoticeResponse update(@PathVariable Long id, @RequestBody NoticeRequest request,
                                 @AuthenticationPrincipal Long adminId) {
        return noticeService.update(id, request, adminId);
    }

    @DeleteMapping("/api/admin/notices/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal Long adminId) {
        noticeService.delete(id, adminId);
        return ResponseEntity.noContent().build();
    }
}
