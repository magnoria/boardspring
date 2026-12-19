package com.sb.boardspring.service;

import com.sb.boardspring.dto.AdminFileResponse;
import com.sb.boardspring.entity.AdminFile;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.AdminFileRepository;
import com.sb.boardspring.repository.UserRepository;
import com.sb.boardspring.repository.StudyNoteRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;

// 관리자 전용 파일 보관함
// (관리자인지 확인은 SecurityConfig 의 /api/admin/** → hasRole("ADMIN") 이 컨트롤러 앞에서 함)
@Service
public class AdminFileService {

    @Transactional(readOnly = true)
    public AdminFile findEntity(Long id) {
        return fileRepository.findById(id).orElseThrow(() ->
                new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
    }

    private static final Logger log = LoggerFactory.getLogger(AdminFileService.class);

    private final AdminFileRepository fileRepository;
    private final UserRepository userRepository;
    private final StudyNoteRepository studyNotes;

    // 파일을 저장할 서버 폴더 — WSL 서버: /var/lib/boardspring/files, 로컬: ./uploads
    @Value("${files.dir}")
    private String filesDir;

    private Path root;

    public AdminFileService(AdminFileRepository fileRepository, UserRepository userRepository,
                            StudyNoteRepository studyNotes) {
        this.fileRepository = fileRepository;
        this.userRepository = userRepository;
        this.studyNotes = studyNotes;
    }

    @PostConstruct
    void init() throws IOException {
        root = Paths.get(filesDir).toAbsolutePath().normalize();
        Files.createDirectories(root);
        log.info("관리자 파일 저장 폴더: {}", root);
    }

    @Transactional(readOnly = true)
    public List<AdminFileResponse> list() {
        return fileRepository.findAllByOrderByIdDesc().stream().map(AdminFileResponse::from).toList();
    }

    @Transactional
    public AdminFileResponse upload(MultipartFile file, String memo, Long adminId) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("올릴 파일을 선택하세요.");
        }
        String name = cleanName(file.getOriginalFilename());
        if (memo != null) {
            memo = memo.strip();
            if (memo.isEmpty()) memo = null;
            else if (memo.length() > 500) throw new IllegalArgumentException("메모는 500자 이하로 입력하세요.");
        }
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new IllegalArgumentException("관리자 정보를 찾을 수 없습니다."));

        // 디스크에는 무작위 이름으로 저장 (사용자가 정한 이름은 경로에 쓰지 않음)
        String storedName = UUID.randomUUID().toString();
        Path target = root.resolve(storedName);
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("파일을 저장하지 못했습니다.", e);
        }

        try {
            AdminFile saved = fileRepository.save(new AdminFile(name, storedName,
                    file.getContentType(), file.getSize(), memo, admin));
            return AdminFileResponse.from(saved);
        } catch (RuntimeException e) {
            // DB 저장이 실패하면 디스크에 남은 파일도 지워서 "주인 없는 파일"이 생기지 않게
            deleteQuietly(target);
            throw e;
        }
    }

    // 다운로드: 파일 정보 + 디스크 경로
    @Transactional(readOnly = true)
    // 활동 기록용 원래 이름 (디스크 파일이 없어도 됨)
    public String nameOf(Long id) {
        return find(id).getOriginalName();
    }

    public Download download(Long id) {
        AdminFile f = find(id);
        Path path = root.resolve(f.getStoredName());
        if (!Files.exists(path)) {
            throw new IllegalArgumentException("서버에서 파일 내용을 찾을 수 없습니다.");
        }
        return new Download(f.getOriginalName(), f.getSize(), path);
    }

    @Transactional
    public void delete(Long id) {
        AdminFile f = find(id);
        studyNotes.findDistinctByFiles_Id(id).forEach(note -> note.removeFile(id));
        studyNotes.flush();
        fileRepository.delete(f);
        fileRepository.flush();          // DB 삭제가 확실히 된 다음에
        deleteQuietly(root.resolve(f.getStoredName()));   // 디스크 파일 삭제
    }

    private AdminFile find(Long id) {
        return fileRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 파일이 존재하지 않습니다."));
    }

    // 원래 이름에서 폴더 부분·제어 문자를 빼고 길이를 자름 (화면 표시·다운로드 이름용)
    public static String cleanName(String original) {
        String name = original == null ? "" : original;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        name = name.replaceAll("[\\p{Cntrl}]", "").strip();
        if (name.isEmpty()) name = "파일";
        if (name.length() > 255) {
            int dot = name.lastIndexOf('.');
            String ext = (dot > 0 && name.length() - dot <= 20) ? name.substring(dot) : "";
            name = name.substring(0, 255 - ext.length()) + ext;
        }
        return name;
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("파일 삭제 실패: {}", path, e);
        }
    }

    public record Download(String name, long size, Path path) {
    }
}
