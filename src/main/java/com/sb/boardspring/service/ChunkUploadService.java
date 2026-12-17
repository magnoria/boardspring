package com.sb.boardspring.service;

import com.sb.boardspring.dto.AdminFileResponse;
import com.sb.boardspring.entity.AdminFile;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.AdminFileRepository;
import com.sb.boardspring.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.BitSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 큰 파일 나눠 올리기 (분할 업로드)
//   Cloudflare 무료 터널은 요청 하나에 약 100MB 까지만 받으므로,
//   화면이 파일을 chunk-size(20MB) 조각으로 잘라 보내고 서버가 한 파일로 이어 붙인다.
//   ① start: 이름·크기 확인, 임시 파일 만들기 → uploadId
//   ② chunk: n번째 조각을 (n × 조각크기) 위치에 씀 — 같은 조각을 다시 보내도 안전(재시도)
//   ③ complete: 조각이 다 왔는지 확인 → 정식 폴더로 옮기고 DB 에 기록
//   진행 중 정보는 메모리에만 둠 → API 를 재시작하면 올리던 것은 처음부터 다시
@Service
public class ChunkUploadService {

    private static final Logger log = LoggerFactory.getLogger(ChunkUploadService.class);
    private static final long STALE_MS = 6 * 60 * 60 * 1000L;      // 6시간 동안 조각이 안 오면 버림
    private static final int MAX_SESSIONS_PER_ADMIN = 5;
    private static final long DISK_MARGIN = 1024L * 1024 * 1024;   // 올린 뒤에도 1GB 는 남아 있게

    private final AdminFileRepository fileRepository;
    private final UserRepository userRepository;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    @Value("${files.dir}")
    private String filesDir;

    @Value("${files.max-size:1073741824}")      // 1GB
    private long maxSize;

    @Value("${files.chunk-size:20971520}")      // 20MB
    private int chunkSize;

    private Path root;
    private Path tmp;

    public ChunkUploadService(AdminFileRepository fileRepository, UserRepository userRepository) {
        this.fileRepository = fileRepository;
        this.userRepository = userRepository;
    }

    @PostConstruct
    void init() throws IOException {
        root = Paths.get(filesDir).toAbsolutePath().normalize();
        tmp = root.resolve(".uploading");     // 같은 디스크 안 → 완료 때 "이름 바꾸기"만으로 옮김
        Files.createDirectories(tmp);
        // 재시작 전에 올리다 만 조각 파일은 이어 갈 수 없으므로 지움
        try (DirectoryStream<Path> left = Files.newDirectoryStream(tmp)) {
            for (Path p : left) Files.deleteIfExists(p);
        }
    }

    public record StartResult(String uploadId, int chunkSize, int totalChunks, long maxSize) {
    }

    public StartResult start(String originalName, long size, String memo, Long adminId) {
        if (size <= 0) throw new IllegalArgumentException("빈 파일은 올릴 수 없습니다.");
        if (size > maxSize) {
            throw new IllegalArgumentException("파일이 너무 큽니다. " + (maxSize / 1024 / 1024) + "MB 이하만 올릴 수 있습니다.");
        }
        String name = AdminFileService.cleanName(originalName);
        if (memo != null) {
            memo = memo.strip();
            if (memo.isEmpty()) memo = null;
            else if (memo.length() > 500) throw new IllegalArgumentException("메모는 500자 이하로 입력하세요.");
        }
        long mine = sessions.values().stream().filter(s -> s.adminId.equals(adminId)).count();
        if (mine >= MAX_SESSIONS_PER_ADMIN) {
            throw new IllegalArgumentException("동시에 올릴 수 있는 파일은 " + MAX_SESSIONS_PER_ADMIN + "개까지입니다. 잠시 뒤 다시 시도하세요.");
        }
        try {
            if (Files.getFileStore(tmp).getUsableSpace() < size + DISK_MARGIN) {
                throw new IllegalArgumentException("서버 저장 공간이 부족합니다.");
            }
            String id = UUID.randomUUID().toString();
            Path part = Files.createFile(tmp.resolve(id));
            int total = (int) ((size + chunkSize - 1) / chunkSize);
            sessions.put(id, new Session(id, name, size, memo, adminId, total, part));
            return new StartResult(id, chunkSize, total, maxSize);
        } catch (IOException e) {
            throw new UncheckedIOException("업로드를 시작하지 못했습니다.", e);
        }
    }

    // n번째 조각 받기: 정확히 예상한 크기만큼만 받음 (더 보내면 중단)
    public int putChunk(String id, int index, InputStream in, Long adminId) {
        Session s = get(id, adminId);
        if (index < 0 || index >= s.totalChunks) throw new IllegalArgumentException("조각 번호가 잘못되었습니다.");
        long offset = (long) index * chunkSize;
        long expected = Math.min(chunkSize, s.size - offset);

        long written = 0;
        try (FileChannel ch = FileChannel.open(s.path, StandardOpenOption.WRITE)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                if (written + n > expected) throw new IllegalArgumentException("조각 크기가 예상보다 큽니다.");
                ByteBuffer bb = ByteBuffer.wrap(buf, 0, n);
                while (bb.hasRemaining()) {
                    written += ch.write(bb, offset + written);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("조각을 저장하지 못했습니다.", e);
        }
        if (written != expected) {
            throw new IllegalArgumentException("조각이 덜 왔습니다 (" + written + "/" + expected + "). 다시 보내 주세요.");
        }
        s.touched = System.currentTimeMillis();
        synchronized (s) {
            s.received.set(index);
            return s.received.cardinality();
        }
    }

    @Transactional
    public AdminFileResponse complete(String id, Long adminId) {
        Session s = get(id, adminId);
        synchronized (s) {
            if (s.received.cardinality() != s.totalChunks) {
                throw new IllegalArgumentException("아직 다 올라오지 않았습니다 (" + s.received.cardinality() + "/" + s.totalChunks + ").");
            }
        }
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new IllegalArgumentException("관리자 정보를 찾을 수 없습니다."));
        String storedName = UUID.randomUUID().toString();
        Path target = root.resolve(storedName);
        try {
            if (Files.size(s.path) != s.size) throw new IllegalArgumentException("파일 크기가 맞지 않습니다. 다시 올려 주세요.");
            Files.move(s.path, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("파일을 옮기지 못했습니다.", e);
        }
        sessions.remove(id);
        try {
            AdminFile saved = fileRepository.saveAndFlush(new AdminFile(s.name, storedName,
                    "application/octet-stream", s.size, s.memo, admin));
            return AdminFileResponse.from(saved);
        } catch (RuntimeException e) {
            deleteQuietly(target);
            throw e;
        }
    }

    public void cancel(String id, Long adminId) {
        Session s = sessions.get(id);
        if (s == null || !s.adminId.equals(adminId)) return;
        sessions.remove(id);
        deleteQuietly(s.path);
    }

    // 1시간마다: 오래 멈춘 업로드의 임시 파일 지우기
    @Scheduled(fixedDelay = 60 * 60 * 1000L)
    void cleanStale() {
        long now = System.currentTimeMillis();
        sessions.values().removeIf(s -> {
            if (now - s.touched < STALE_MS) return false;
            deleteQuietly(s.path);
            log.info("오래 멈춘 분할 업로드 정리: {}", s.name);
            return true;
        });
    }

    private Session get(String id, Long adminId) {
        Session s = sessions.get(id);
        if (s == null || !s.adminId.equals(adminId)) {
            throw new IllegalArgumentException("업로드 정보가 없습니다. 처음부터 다시 올려 주세요.");
        }
        return s;
    }

    private void deleteQuietly(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            log.warn("임시 파일 삭제 실패: {}", p, e);
        }
    }

    private static final class Session {
        final String id;
        final String name;
        final long size;
        final String memo;
        final Long adminId;
        final int totalChunks;
        final Path path;
        final BitSet received = new BitSet();
        volatile long touched = System.currentTimeMillis();

        Session(String id, String name, long size, String memo, Long adminId, int totalChunks, Path path) {
            this.id = id;
            this.name = name;
            this.size = size;
            this.memo = memo;
            this.adminId = adminId;
            this.totalChunks = totalChunks;
            this.path = path;
        }
    }
}
