package com.sb.boardspring.repository;

import com.sb.boardspring.entity.MemberNote;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface MemberNoteRepository extends JpaRepository<MemberNote, Long> {
    List<MemberNote> findByUserIdOrderByUpdatedAtDesc(Long userId);
    Optional<MemberNote> findByIdAndUserId(Long id, Long userId);
    List<MemberNote> findBySharedTrueOrderByUpdatedAtDesc();
    Optional<MemberNote> findByIdAndSharedTrue(Long id);

    @Query("select n from MemberNote n join fetch n.user where n.blockedAt is not null order by n.blockedAt desc")
    List<MemberNote> findBlocked();

    // 공유를 켜고 끄는 일과 관리자가 내리는 일이 겹치면 한 줄로 세운다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from MemberNote n where n.id = :id")
    Optional<MemberNote> findLockedById(Long id);
}
