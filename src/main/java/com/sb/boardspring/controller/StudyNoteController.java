package com.sb.boardspring.controller;

import com.sb.boardspring.entity.StudyNote;
import com.sb.boardspring.dto.AdminFileResponse;
import com.sb.boardspring.repository.StudyNoteRepository;
import com.sb.boardspring.service.AdminFileService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/admin/study-notes")
@RequiredArgsConstructor
public class StudyNoteController {
    private final StudyNoteRepository notes;
    private final AdminFileService files;

    public record Draft(
            @NotBlank(message = "제목을 입력하세요.") @Size(max = 120, message = "제목은 120자까지 쓸 수 있습니다.") String title,
            @NotBlank(message = "주제를 입력하세요.") @Size(max = 60, message = "주제는 60자까지 쓸 수 있습니다.") String topic,
            @NotBlank(message = "내용을 입력하세요.") @Size(max = 50_000, message = "내용은 5만 자까지 쓸 수 있습니다.") String body,
            @Size(max = 12, message = "태그는 12개까지 넣을 수 있습니다.")
            List<@NotBlank(message = "빈 태그는 넣을 수 없습니다.") @Size(max = 40, message = "태그 하나는 40자까지 쓸 수 있습니다.") String> tags) {}

    public record Summary(Long id, String title, String topic, java.time.Instant updatedAt, List<String> tags) {
        static Summary from(StudyNote note) {
            return new Summary(note.getId(), note.getTitle(), note.getTopic(), note.getUpdatedAt(),
                    List.copyOf(note.getTags()));
        }
    }

    public record Attachment(Long id, String name, String contentType, long size) {
        static Attachment from(com.sb.boardspring.entity.AdminFile file) {
            return new Attachment(file.getId(), file.getOriginalName(), file.getContentType(), file.getSize());
        }
    }

    public record Detail(Long id, String title, String topic, String body, java.time.Instant updatedAt,
                         List<String> tags, List<Attachment> attachments) {
        static Detail from(StudyNote note) {
            return new Detail(note.getId(), note.getTitle(), note.getTopic(), note.getBody(),
                    note.getUpdatedAt(), List.copyOf(note.getTags()),
                    note.getFiles().stream().map(Attachment::from).toList());
        }
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<List<Summary>> list(@RequestParam(defaultValue = "") String q) {
        String query = q.strip().toLowerCase();
        if (query.length() > 200) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "검색어가 너무 깁니다.");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(notes.search(query, "%" + query + "%").stream().map(Summary::from).toList());
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<Detail> read(@PathVariable long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Detail.from(find(id)));
    }

    @PostMapping
    public ResponseEntity<Detail> create(@Valid @RequestBody Draft draft) {
        StudyNote note = new StudyNote(draft.title(), draft.topic(), draft.body());
        note.setTags(cleanTags(draft.tags()));
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(Detail.from(notes.save(note)));
    }

    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<Detail> update(@PathVariable long id, @Valid @RequestBody Draft draft) {
        StudyNote note = find(id);
        note.revise(draft.title(), draft.topic(), draft.body());
        note.setTags(cleanTags(draft.tags()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Detail.from(note));
    }

    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<Attachment> attach(@PathVariable long id, @RequestParam MultipartFile file,
                                             @AuthenticationPrincipal Long adminId) {
        StudyNote note = find(id);
        AdminFileResponse saved = files.upload(file, null, adminId);
        note.addFile(files.findEntity(saved.id()));
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(new Attachment(saved.id(), saved.name(), saved.contentType(), saved.size()));
    }

    @DeleteMapping("/{id}/attachments/{fileId}")
    @Transactional
    public ResponseEntity<Void> detach(@PathVariable long id, @PathVariable long fileId) {
        StudyNote note = find(id);
        if (note.getFiles().stream().noneMatch(file -> file.getId() == fileId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        note.removeFile(fileId);
        return ResponseEntity.noContent().build();
    }

    private List<String> cleanTags(List<String> tags) {
        if (tags == null) return List.of();
        return tags.stream().map(String::strip).filter(tag -> !tag.isEmpty()).distinct().toList();
    }

    private StudyNote find(long id) {
        return notes.findById(id).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "학습 노트를 찾을 수 없습니다."));
    }
}
