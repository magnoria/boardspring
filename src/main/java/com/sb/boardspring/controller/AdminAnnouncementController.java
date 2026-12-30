package com.sb.boardspring.controller;

import com.sb.boardspring.service.AnnouncementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/announcements")
@RequiredArgsConstructor
public class AdminAnnouncementController {
    private final AnnouncementService announcements;

    // all 과 userIds 중 하나를 꼭 정한다 → 고른 회원이 빠진 요청이 전체로 나가지 않게
    public record Draft(String title, String body, boolean all, List<Long> userIds) {}

    @GetMapping
    public List<AnnouncementService.Sent> recent() { return announcements.recent(); }

    @GetMapping("/recipients")
    public List<AnnouncementService.Recipient> recipients() { return announcements.recipients(); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AnnouncementService.Sent send(@AuthenticationPrincipal Long adminId, @RequestBody Draft draft) {
        List<Long> chosen = draft.userIds() == null ? List.of() : draft.userIds();
        return announcements.send(adminId, draft.title(), draft.body(), draft.all() ? null : chosen);
    }
}
