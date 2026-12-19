package com.sb.boardspring.service;

import com.sb.boardspring.dto.ServerStatusResponse;
import com.sb.boardspring.dto.ServerStatusResponse.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.TimeUnit;

// 관리자 "서버 상태" 화면: API·DB·디스크·백업·systemd 서비스를 한 번에 모아 봄
// (관리자인지 확인은 SecurityConfig 의 /api/admin/** → hasRole("ADMIN"))
//
// 서비스·백업 정보는 `systemctl show` 로 읽는다. 읽기 전용 명령이라 root 가 아닌 magnoria 계정으로도 된다.
// 백업 폴더(/var/backups/boardspring-postgres)는 postgres 만 열 수 있어서 파일을 직접 보지 않고,
// 백업 서비스가 "언제 끝났고 성공했는지"를 systemd 에게 묻는다.
// 윈도우에서 로컬로 돌리면 systemctl 이 없으므로 그 칸은 UNKNOWN(확인 불가)으로 나온다.
@Service
public class ServerStatusService {

    private static final Logger log = LoggerFactory.getLogger(ServerStatusService.class);

    static final String OK = "OK", WARN = "WARN", DOWN = "DOWN", UNKNOWN = "UNKNOWN";

    private static final String BACKUP_SERVICE = "boardspring-db-backup.service";
    private static final String BACKUP_TIMER = "boardspring-db-backup.timer";
    private static final Duration BACKUP_MAX_AGE = Duration.ofHours(26);   // 매일 03:00 + 여유 2시간
    private static final double DISK_WARN_RATIO = 0.10;                    // 남은 양 10% 미만이면 주의
    private static final double DISK_DOWN_RATIO = 0.03;                    // 3% 미만이면 문제

    private final JdbcTemplate jdbc;
    private final Environment env;

    @Value("${files.dir}")
    private String filesDir;

    // 화면에 보여 줄 서비스 "유닛이름:표시이름" (쉼표로 구분)
    @Value("${status.units:boardspring-api.service:Spring API,postgresql@18-main.service:PostgreSQL,nginx.service:nginx,boardspring-tunnel.service:Cloudflare 터널}")
    private String unitsSetting;

    public ServerStatusService(JdbcTemplate jdbc, Environment env) {
        this.jdbc = jdbc;
        this.env = env;
    }

    public ServerStatusResponse status() {
        Api api = api();
        Db db = db();
        Disk disk = disk();

        // 서비스 + 백업을 systemctl 한 번으로 읽음
        Map<String, String> labels = units();
        List<String> query = new ArrayList<>(labels.keySet());
        query.add(BACKUP_SERVICE);
        query.add(BACKUP_TIMER);
        Map<String, Map<String, String>> units = systemctlShow(query);

        List<ServiceState> services = new ArrayList<>();
        labels.forEach((unit, label) -> services.add(service(unit, label, units)));
        Backup backup = backup(units);

        List<String> levels = new ArrayList<>(List.of(api.level(), db.level(), disk.level(), backup.level()));
        services.forEach(s -> levels.add(s.level()));
        return new ServerStatusResponse(worst(levels), LocalDateTime.now(), api, db, disk, backup, services);
    }

    private Api api() {
        var runtime = ManagementFactory.getRuntimeMXBean();
        var heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        String profile = String.join(",", env.getActiveProfiles());
        return new Api(OK,
                toLocal(runtime.getStartTime()),
                runtime.getUptime() / 1000,
                System.getProperty("java.version"),
                profile.isEmpty() ? "default" : profile,
                heap.getUsed(),
                heap.getMax());
    }

    private Db db() {
        try {
            long start = System.nanoTime();
            jdbc.queryForObject("SELECT 1", Integer.class);
            long latency = (System.nanoTime() - start) / 1_000_000;
            String version = jdbc.queryForObject("SELECT version()", String.class);
            Long size = null;
            try {
                size = jdbc.queryForObject("SELECT pg_database_size(current_database())", Long.class);
            } catch (Exception e) {
                // PostgreSQL 이 아닌 DB(로컬 MySQL 등)면 크기는 비워 둠
            }
            return new Db(latency > 1000 ? WARN : OK, latency, shortVersion(version), size, null);
        } catch (Exception e) {
            // 자세한 오류는 서버 로그에만 (화면에는 종류만)
            log.warn("서버 상태: DB 확인 실패", e);
            return new Db(DOWN, null, null, null, "DB 에 연결할 수 없습니다 (" + e.getClass().getSimpleName() + ")");
        }
    }

    private Disk disk() {
        Path path = Paths.get(filesDir).toAbsolutePath().normalize();
        File file = path.toFile();
        while (file != null && !file.exists()) file = file.getParentFile();   // 폴더가 아직 없으면 위 폴더 기준
        if (file == null) return new Disk(UNKNOWN, path.toString(), 0, 0, 0);
        long total = file.getTotalSpace();
        long usable = file.getUsableSpace();                 // 이 프로그램(magnoria)이 쓸 수 있는 양
        long used = total - file.getFreeSpace();             // 실제로 차 있는 양
        long capacity = used + usable;                       // df 와 같은 기준
        String level = OK;
        if (capacity <= 0) level = UNKNOWN;
        else if ((double) usable / capacity < DISK_DOWN_RATIO) level = DOWN;
        else if ((double) usable / capacity < DISK_WARN_RATIO) level = WARN;
        return new Disk(level, path.toString(), total, used, usable);
    }

    private ServiceState service(String unit, String label, Map<String, Map<String, String>> units) {
        Map<String, String> p = units.get(unit);
        if (p == null) return new ServiceState(unit, label, UNKNOWN, "확인 불가", null);
        String state = p.getOrDefault("ActiveState", "unknown");
        String level = switch (state) {
            case "active" -> OK;
            case "activating", "reloading" -> WARN;
            default -> DOWN;   // inactive, failed ...
        };
        return new ServiceState(unit, label, level, state, unixTime(p.get("ActiveEnterTimestamp")));
    }

    private Backup backup(Map<String, Map<String, String>> units) {
        Map<String, String> service = units.get(BACKUP_SERVICE);
        Map<String, String> timer = units.get(BACKUP_TIMER);
        if (service == null || timer == null) {
            return new Backup(UNKNOWN, null, null, null, "systemd 정보를 읽을 수 없습니다 (WSL 서버에서만 확인됨)");
        }
        LocalDateTime lastRun = unixTime(service.get("ExecMainExitTimestamp"));
        String result = service.getOrDefault("Result", "unknown");
        LocalDateTime next = unixTime(timer.get("NextElapseUSecRealtime"));
        boolean timerOn = "active".equals(timer.get("ActiveState"));

        if (!"success".equals(result)) {
            return new Backup(DOWN, lastRun, result, next, "마지막 백업이 실패했습니다");
        }
        if (lastRun == null) {
            return new Backup(WARN, null, result, next, "아직 한 번도 백업하지 않았습니다");
        }
        if (Duration.between(lastRun, LocalDateTime.now()).compareTo(BACKUP_MAX_AGE) > 0) {
            return new Backup(WARN, lastRun, result, next, "마지막 백업이 26시간보다 오래되었습니다");
        }
        if (!timerOn) {
            return new Backup(WARN, lastRun, result, next, "자동 백업(timer)이 꺼져 있습니다");
        }
        return new Backup(OK, lastRun, result, next, null);
    }

    // `systemctl show --timestamp=unix A B C -p ...` → 유닛 이름별 속성
    // (사용자 입력이 아니라 설정에 적힌 고정 유닛 이름만 넘김)
    private Map<String, Map<String, String>> systemctlShow(List<String> unitNames) {
        List<String> cmd = new ArrayList<>(List.of("systemctl", "show", "--timestamp=unix"));
        cmd.addAll(unitNames);
        for (String prop : List.of("Id", "ActiveState", "ActiveEnterTimestamp", "Result",
                "ExecMainExitTimestamp", "NextElapseUSecRealtime")) {
            cmd.add("-p");
            cmd.add(prop);
        }
        Map<String, Map<String, String>> result = new HashMap<>();
        try {
            Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            List<String> lines = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) lines.add(line);
            }
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return result;
            }
            // 유닛마다 빈 줄로 나뉨
            Map<String, String> current = new HashMap<>();
            lines.add("");
            for (String line : lines) {
                if (line.isBlank()) {
                    if (current.containsKey("Id")) result.put(current.get("Id"), current);
                    current = new HashMap<>();
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq > 0) current.put(line.substring(0, eq), line.substring(eq + 1));
            }
        } catch (Exception e) {
            // 윈도우 로컬 등 systemctl 이 없는 곳
            log.debug("서버 상태: systemctl 을 실행할 수 없음 ({})", e.getMessage());
        }
        return result;
    }

    private Map<String, String> units() {
        Map<String, String> map = new LinkedHashMap<>();
        for (String item : unitsSetting.split(",")) {
            int colon = item.indexOf(':');
            if (colon <= 0) continue;
            map.put(item.substring(0, colon).trim(), item.substring(colon + 1).trim());
        }
        return map;
    }

    // "@1797530446" → 시각, 빈 값이면 null
    private static LocalDateTime unixTime(String value) {
        if (value == null || !value.startsWith("@")) return null;
        try {
            return toLocal(Long.parseLong(value.substring(1)) * 1000);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static LocalDateTime toLocal(long epochMillis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault());
    }

    // "PostgreSQL 18.1 (Ubuntu ...) on x86_64 ..." → "PostgreSQL 18.1"
    private static String shortVersion(String version) {
        if (version == null) return null;
        String[] parts = version.split(" ");
        return parts.length >= 2 ? parts[0] + " " + parts[1] : version;
    }

    // 가장 나쁜 상태 (UNKNOWN 은 "확인 못 함"이라 전체 판정에서 뺌)
    private static String worst(List<String> levels) {
        if (levels.contains(DOWN)) return DOWN;
        if (levels.contains(WARN)) return WARN;
        return OK;
    }
}
