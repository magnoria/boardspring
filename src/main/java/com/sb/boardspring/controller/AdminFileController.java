package com.sb.boardspring.controller;

import com.sb.boardspring.dto.AdminFileResponse;
import com.sb.boardspring.service.ActivityLogService;
import com.sb.boardspring.service.AdminFileService;
import com.sb.boardspring.service.ChunkUploadService;
import com.sb.boardspring.service.DownloadLinkService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

// 관리자 전용 파일 보관함 — /api/admin/** 라서 ROLE_ADMIN 만 통과 (일반 회원·비로그인은 403)
@RestController
@RequestMapping("/api/admin/files")
public class AdminFileController {

    private final AdminFileService fileService;
    private final ChunkUploadService chunkService;
    private final DownloadLinkService linkService;
    private final ActivityLogService activityLog;

    public AdminFileController(AdminFileService fileService, ChunkUploadService chunkService,
                               DownloadLinkService linkService, ActivityLogService activityLog) {
        this.fileService = fileService;
        this.chunkService = chunkService;
        this.linkService = linkService;
        this.activityLog = activityLog;
    }

    private void logUpload(AdminFileResponse f, Long adminId) {
        activityLog.record(ActivityLogService.ADMIN, "FILE_UPLOAD", adminId, "FILE", f.id(),
                f.name() + " (" + f.size() + " bytes)");
    }

    // ===== 큰 파일 나눠 올리기 (1GB 까지) =====
    public record StartRequest(String name, long size, String memo) {
    }

    // ① 시작: { name, size, memo } → { uploadId, chunkSize, totalChunks }
    @PostMapping("/uploads")
    public ResponseEntity<ChunkUploadService.StartResult> startUpload(@RequestBody StartRequest req,
                                                                     @AuthenticationPrincipal Long adminId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(chunkService.start(req.name(), req.size(), req.memo(), adminId));
    }

    // ② 조각: 몸통에 조각 바이트를 그대로 (Content-Type: application/octet-stream)
    @PutMapping("/uploads/{uploadId}/chunks/{index}")
    public ResponseEntity<Map<String, Integer>> putChunk(@PathVariable String uploadId, @PathVariable int index,
                                                         HttpServletRequest request,
                                                         @AuthenticationPrincipal Long adminId) throws IOException {
        int received = chunkService.putChunk(uploadId, index, request.getInputStream(), adminId);
        return ResponseEntity.ok(Map.of("received", received));
    }

    // ③ 완료: 조각을 다 받았으면 정식 파일로
    @PostMapping("/uploads/{uploadId}/complete")
    public ResponseEntity<AdminFileResponse> completeUpload(@PathVariable String uploadId,
                                                            @AuthenticationPrincipal Long adminId) {
        AdminFileResponse saved = chunkService.complete(uploadId, adminId);
        logUpload(saved, adminId);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // 취소: 임시 파일 삭제
    @DeleteMapping("/uploads/{uploadId}")
    public ResponseEntity<Void> cancelUpload(@PathVariable String uploadId, @AuthenticationPrincipal Long adminId) {
        chunkService.cancel(uploadId, adminId);
        return ResponseEntity.noContent().build();
    }

    // 짧게 쓰는 받기 주소 만들기 → 브라우저가 이 주소로 직접 내려받음 (5분 유효)
    @PostMapping("/{id}/download-link")
    public ResponseEntity<Map<String, String>> downloadLink(@PathVariable Long id, @AuthenticationPrincipal Long adminId) {
        AdminFileService.Download d = fileService.download(id);   // 파일이 실제로 있는지 먼저 확인
        activityLog.record(ActivityLogService.ADMIN, "FILE_DOWNLOAD", adminId, "FILE", id, d.name());
        return ResponseEntity.ok(Map.of("url", "/api/files/download/" + linkService.create(id)));
    }

    @GetMapping
    public ResponseEntity<List<AdminFileResponse>> list() {
        return ResponseEntity.ok(fileService.list());
    }

    // POST /api/admin/files  (multipart/form-data: file, memo)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AdminFileResponse> upload(@RequestParam(value = "file", required = false) MultipartFile file,
                                                    @RequestParam(value = "memo", required = false) String memo,
                                                    @AuthenticationPrincipal Long adminId) {
        AdminFileResponse saved = fileService.upload(file, memo, adminId);
        logUpload(saved, adminId);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // 항상 "내려받기"(attachment) + octet-stream 으로 보냄
    //  → 올린 html/svg 파일이 브라우저에서 열려 스크립트가 실행되는 일(XSS)을 막음
    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id, @AuthenticationPrincipal Long adminId) {
        AdminFileService.Download d = fileService.download(id);
        activityLog.record(ActivityLogService.ADMIN, "FILE_DOWNLOAD", adminId, "FILE", id, d.name());
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(d.name(), StandardCharsets.UTF_8)   // 한글 이름도 깨지지 않게 (filename*=UTF-8'')
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(d.path()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal Long adminId) {
        String name = fileService.nameOf(id);
        fileService.delete(id);
        activityLog.record(ActivityLogService.ADMIN, "FILE_DELETE", adminId, "FILE", id, name);
        return ResponseEntity.noContent().build();
    }
}
