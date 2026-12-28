package com.sb.boardspring.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.stream.Collectors;

// 서비스에서 던진 예외를 { "message": "..." } JSON 과 알맞은 상태 코드로 바꿔 줌
// (이게 없으면 모든 예외가 500 → 화면에서 원인을 알 수 없음)
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String BAD_INPUT = "입력한 내용을 확인해 주세요.";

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

    // 상태 코드를 정해 던진 예외 (로그인 시도 제한 429, 없는 노트 404 등).
    // 이유를 적어 둔 것만 보낸다. 없으면 화면이 상태 코드에 맞는 안내를 보여 준다 (auth.js)
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleStatus(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).headers(e.getHeaders())
                .body(e.getReason() == null ? Map.of() : Map.of("message", e.getReason()));
    }

    // @Valid 검사 실패: 입력칸에 적어 둔 안내 문구를 모아서 보낸다
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleInvalid(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage).distinct().sorted().collect(Collectors.joining(" "));
        return ResponseEntity.badRequest().body(Map.of("message", message.isBlank() ? BAD_INPUT : message));
    }

    // 읽을 수 없는 본문이나 주소의 값 (예: /api/posts/abc) — 라이브러리의 영어 문구를 내보내지 않는다
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Map<String, String>> handleUnreadable(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("message", BAD_INPUT));
    }

    // 업로드 크기 제한(spring.servlet.multipart.max-file-size)을 넘었을 때
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleTooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(Map.of("message", "파일이 너무 큽니다. 50MB 이하만 올릴 수 있습니다."));
    }
}
