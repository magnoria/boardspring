package com.sb.boardspring.repository;

import com.sb.boardspring.entity.Meetup;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Optional;

public interface MeetupRepository extends JpaRepository<Meetup, Long> {
    // from 이상, to 미만
    @EntityGraph(attributePaths = "creator")
    @Query("select m from Meetup m where m.startsAt >= :from and m.startsAt < :to")
    Page<Meetup> findBetween(LocalDateTime from, LocalDateTime to, Pageable pageable);

    // 같은 일정의 변경(참석·사진·후기·수정·삭제)을 하나씩 처리한다 → 중복 답이나 사진 개수 초과를 막음
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Meetup m where m.id = :id")
    Optional<Meetup> findByIdForUpdate(Long id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Meetup m where m.id = :id")
    void deleteDirectly(Long id);
}
