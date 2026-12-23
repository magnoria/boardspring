package com.sb.boardspring.controller;

import com.sb.boardspring.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me/notifications")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationService notifications;

    public record UnreadCount(long count) {}
    public record ReadAllResult(int updated) {}

    @GetMapping
    public ResponseEntity<Page<NotificationService.Detail>> list(@AuthenticationPrincipal Long userId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(notifications.list(userId, page, size));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<UnreadCount> unreadCount(@AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new UnreadCount(notifications.unreadCount(userId)));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<NotificationService.Detail> markRead(@AuthenticationPrincipal Long userId,
            @PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(notifications.markRead(userId, id));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<ReadAllResult> markAllRead(@AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ReadAllResult(notifications.markAllRead(userId)));
    }
}
