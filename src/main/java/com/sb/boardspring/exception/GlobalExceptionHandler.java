package com.sb.boardspring.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.Map;

// 서비스에서 던진 예외를 { "message": "..." } JSON 과 알맞은 상태 코드로 바꿔 줌
// (이게 없으면 모든 예외가 500 → 화면에서 원인을 알 수 없음)
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 잘못된 요청: 이메일 중복, 비밀번호 틀림 등
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
    }

    // 허용 안 됨: 승인 대기·거절된 회원
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Map<String, String>> handleForbidden(ForbiddenException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
    }

    // 업로드 크기 제한(spring.servlet.multipart.max-file-size)을 넘었을 때
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleTooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(Map.of("message", "파일이 너무 큽니다. 50MB 이하만 올릴 수 있습니다."));
    }
}
