package com.sb.boardspring.dto;

import java.time.LocalDateTime;
import java.util.List;

// 관리자 "서버 상태" 화면 한 장에 필요한 값 전부
// level 은 OK(정상) / WARN(주의) / DOWN(문제) / UNKNOWN(확인 불가) 중 하나
public record ServerStatusResponse(
        String overall,
        LocalDateTime checkedAt,
        Api api,
        Db db,
        Disk disk,
        Backup backup,
        List<ServiceState> services) {

    // API(Spring) 자신: 응답했다는 것 자체가 "살아 있음"
    public record Api(String level, LocalDateTime startedAt, long uptimeSeconds,
                      String javaVersion, String profile, long heapUsed, long heapMax) {
    }

    // DB: SELECT 1 에 걸린 시간, 버전, DB 크기
    public record Db(String level, Long latencyMs, String version, Long sizeBytes, String message) {
    }

    // 파일 보관함이 있는 디스크의 전체·사용·남은 양
    // (리눅스는 root 용으로 약 5% 를 남겨 두므로 used + usable 이 total 보다 작다. df 의 Use% = used / (used + usable))
    public record Disk(String level, String path, long totalBytes, long usedBytes, long usableBytes) {
    }

    // DB 자동 백업(systemd timer): 마지막 실행 시각·결과, 다음 실행 시각
    public record Backup(String level, LocalDateTime lastRunAt, String result,
                         LocalDateTime nextRunAt, String message) {
    }

    // systemd 서비스 하나 (nginx, PostgreSQL, 터널 ...)
    public record ServiceState(String unit, String label, String level, String state, LocalDateTime since) {
    }
}
