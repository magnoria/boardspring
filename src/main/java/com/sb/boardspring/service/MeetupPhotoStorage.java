package com.sb.boardspring.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

// 일정 사진 파일. files.dir 아래에 두므로 매일 하는 파일 백업에 함께 들어간다
@Component
public class MeetupPhotoStorage {
    private static final Logger log = LoggerFactory.getLogger(MeetupPhotoStorage.class);

    @Value("${files.dir}")
    private String filesDir;

    private Path root;

    @PostConstruct
    void init() throws IOException {
        root = Paths.get(filesDir).toAbsolutePath().normalize().resolve("meetups");
        Files.createDirectories(root);
    }

    // 이름이나 요청이 말하는 형식은 믿지 않고 내용의 첫 바이트로 판단한다. 사진이 아니면 null
    public static String detectType(byte[] data) {
        if (startsWith(data, 0, 0xFF, 0xD8, 0xFF)) return "image/jpeg";
        if (startsWith(data, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) return "image/png";
        if (data.length >= 12 && "RIFF".equals(ascii(data, 0)) && "WEBP".equals(ascii(data, 8))) return "image/webp";
        return null;
    }

    // 저장이 끝나기 전에 DB 작업이 취소되면 파일도 지운다
    public String save(byte[] data) {
        String storedName = UUID.randomUUID().toString();
        Path target = root.resolve(storedName);
        afterTransaction(TransactionSynchronization.STATUS_ROLLED_BACK, target);
        try {
            Files.write(target, data);
        } catch (IOException e) {
            throw new UncheckedIOException("사진을 저장하지 못했습니다.", e);
        }
        return storedName;
    }

    // DB 삭제가 확정된 뒤에 파일을 지운다
    public void deleteAfterCommit(String storedName) {
        afterTransaction(TransactionSynchronization.STATUS_COMMITTED, root.resolve(storedName));
    }

    public Path path(String storedName) { return root.resolve(storedName); }

    private void afterTransaction(int wanted, Path file) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != wanted) return;
                try {
                    Files.deleteIfExists(file);
                } catch (IOException e) {
                    log.warn("사진 파일 삭제 실패: {}", file, e);
                }
            }
        });
    }

    private static boolean startsWith(byte[] data, int from, int... expected) {
        if (data.length < from + expected.length) return false;
        for (int i = 0; i < expected.length; i++) if ((data[from + i] & 0xFF) != expected[i]) return false;
        return true;
    }

    private static String ascii(byte[] data, int from) {
        return new String(data, from, 4, StandardCharsets.US_ASCII);
    }
}
