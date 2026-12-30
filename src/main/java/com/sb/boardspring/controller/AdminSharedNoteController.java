package com.sb.boardspring.controller;

import com.sb.boardspring.service.SharedNoteModerationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// 관리자인지는 SecurityConfig 가 /api/admin/** 앞에서 확인한다
@RestController
@RequestMapping("/api/admin/shared-notes")
@RequiredArgsConstructor
public class AdminSharedNoteController {
    private final SharedNoteModerationService moderation;

    public record Reason(String reason) {}

    @GetMapping("/blocked")
    public ResponseEntity<List<SharedNoteModerationService.Blocked>> blocked(@AuthenticationPrincipal Long adminId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(moderation.blocked(adminId));
    }

    @PutMapping("/{id}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void takeDown(@PathVariable Long id, @RequestBody Reason body, @AuthenticationPrincipal Long adminId) {
        moderation.takeDown(adminId, id, body.reason());
    }

    @DeleteMapping("/{id}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void allow(@PathVariable Long id, @AuthenticationPrincipal Long adminId) {
        moderation.allow(adminId, id);
    }
}
