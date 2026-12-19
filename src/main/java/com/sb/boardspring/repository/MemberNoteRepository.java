package com.sb.boardspring.repository;

import com.sb.boardspring.entity.MemberNote;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MemberNoteRepository extends JpaRepository<MemberNote, Long> {
    List<MemberNote> findByUserIdOrderByUpdatedAtDesc(Long userId);
    Optional<MemberNote> findByIdAndUserId(Long id, Long userId);
    List<MemberNote> findBySharedTrueOrderByUpdatedAtDesc();
    Optional<MemberNote> findByIdAndSharedTrue(Long id);
}
