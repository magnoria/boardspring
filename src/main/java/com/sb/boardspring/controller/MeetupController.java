package com.sb.boardspring.controller;

import com.sb.boardspring.service.MeetupService;
import com.sb.boardspring.service.MeetupService.Detail;
import com.sb.boardspring.service.MeetupService.Draft;
import com.sb.boardspring.service.MeetupService.PageOf;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.YearMonth;

// 로그인한 회원만 (SecurityConfig 의 anyRequest().authenticated()), 체험 계정은 서비스에서 403
@RestController
@RequestMapping("/api/meetups")
@RequiredArgsConstructor
public class MeetupController {
    private final MeetupService service;

    public record AttendRequest(boolean going) {}
    public record ReviewRequest(String content) {}

    @GetMapping
    public ResponseEntity<PageOf> list(@RequestParam(defaultValue = "false") boolean past,
                                       @RequestParam(required = false) YearMonth month,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "12") int size,
                                       @AuthenticationPrincipal Long userId) {
        return ok(service.list(userId, past, month, page, size));
    }

    @GetMapping("/calendar")
    public ResponseEntity<java.util.List<MeetupService.CalendarItem>> calendar(@RequestParam YearMonth month,
                                                                                @AuthenticationPrincipal Long userId) {
        return ok(service.calendar(userId, month));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Detail> read(@PathVariable Long id, @AuthenticationPrincipal Long userId) {
        return ok(service.read(id, userId));
    }

    @PostMapping
    public ResponseEntity<Detail> create(@RequestBody Draft draft, @AuthenticationPrincipal Long userId) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.create(draft, userId));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Detail> update(@PathVariable Long id, @RequestBody Draft draft, @AuthenticationPrincipal Long userId) {
        return ok(service.update(id, draft, userId));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal Long userId) {
        service.delete(id, userId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/attendance")
    public ResponseEntity<Detail> attend(@PathVariable Long id, @RequestBody AttendRequest request,
                                         @AuthenticationPrincipal Long userId) {
        return ok(service.attend(id, request.going(), userId));
    }

    @PostMapping(value = "/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Detail> addPhoto(@PathVariable Long id, @RequestParam MultipartFile file,
                                           @AuthenticationPrincipal Long userId) throws IOException {
        // 메모리에 읽기 전에 크기부터 확인
        if (file.getSize() > MeetupService.MAX_PHOTO_BYTES)
            throw new IllegalArgumentException("사진은 한 장에 8MB 이하만 올릴 수 있습니다.");
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(service.addPhoto(id, file.getBytes(), userId));
    }

    @GetMapping("/{id}/photos/{photoId}")
    public ResponseEntity<Resource> photo(@PathVariable Long id, @PathVariable Long photoId,
                                          @AuthenticationPrincipal Long userId) {
        MeetupService.PhotoFile photo = service.photo(id, photoId, userId);
        FileSystemResource file = new FileSystemResource(photo.path());
        if (!file.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(photo.contentType())).body(file);
    }

    @DeleteMapping("/{id}/photos/{photoId}")
    public ResponseEntity<Detail> deletePhoto(@PathVariable Long id, @PathVariable Long photoId,
                                              @AuthenticationPrincipal Long userId) {
        return ok(service.deletePhoto(id, photoId, userId));
    }

    // 내 후기 쓰기·고치기
    @PutMapping("/{id}/review")
    public ResponseEntity<Detail> review(@PathVariable Long id, @RequestBody ReviewRequest request,
                                         @AuthenticationPrincipal Long userId) {
        return ok(service.review(id, request.content(), userId));
    }

    @DeleteMapping("/{id}/reviews/{authorId}")
    public ResponseEntity<Detail> deleteReview(@PathVariable Long id, @PathVariable Long authorId,
                                               @AuthenticationPrincipal Long userId) {
        return ok(service.deleteReview(id, authorId, userId));
    }

    private static <T> ResponseEntity<T> ok(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
