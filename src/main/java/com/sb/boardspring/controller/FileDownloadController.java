package com.sb.boardspring.controller;

import com.sb.boardspring.service.AdminFileService;
import com.sb.boardspring.service.DownloadLinkService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

// 짧게 쓰는 받기 주소로 내려받기 (로그인 헤더 없이, 주소 안의 무작위 값으로 확인)
// Resource 를 돌려주면 Spring 이 Range 요청(이어받기)도 처리해 줌
@RestController
public class FileDownloadController {

    private final AdminFileService fileService;
    private final DownloadLinkService linkService;

    public FileDownloadController(AdminFileService fileService, DownloadLinkService linkService) {
        this.fileService = fileService;
        this.linkService = linkService;
    }

    @GetMapping("/api/files/download/{token}")
    public ResponseEntity<Resource> download(@PathVariable String token) {
        AdminFileService.Download d = fileService.download(linkService.resolve(token));
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(d.name(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("Referrer-Policy", "no-referrer")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(d.path()));
    }
}
