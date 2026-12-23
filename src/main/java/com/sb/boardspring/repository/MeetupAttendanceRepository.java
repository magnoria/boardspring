package com.sb.boardspring.repository;

import com.sb.boardspring.entity.MeetupAttendance;
import com.sb.boardspring.entity.NotificationType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MeetupAttendanceRepository extends JpaRepository<MeetupAttendance, Long> {
    @EntityGraph(attributePaths = "user")
    List<MeetupAttendance> findByMeetupIdOrderByIdAsc(Long meetupId);

    Optional<MeetupAttendance> findByMeetupIdAndUserId(Long meetupId, Long userId);

    // 목록 한 쪽의 참석 인원을 한 번에: [meetupId, count]
    @Query("select a.meetup.id, count(a) from MeetupAttendance a where a.going = true and a.meetup.id in :ids group by a.meetup.id")
    List<Object[]> countGoing(Collection<Long> ids);

    // 목록 한 쪽에서 내 답: [meetupId, going]
    @Query("select a.meetup.id, a.going from MeetupAttendance a where a.user.id = :userId and a.meetup.id in :ids")
    List<Object[]> findMine(Long userId, Collection<Long> ids);

    // 하루 전 알림을 아직 못 받은 참석자
    @Query("select a from MeetupAttendance a join fetch a.meetup m join fetch m.creator join fetch a.user u "
            + "where a.going = true and m.startsAt >= :from and m.startsAt < :to "
            + "and not exists (select n.id from Notification n where n.type = :type and n.sourceId = m.id and n.recipient = u)")
    List<MeetupAttendance> findWithoutReminder(LocalDateTime from, LocalDateTime to, NotificationType type);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from MeetupAttendance a where a.meetup.id = :meetupId")
    void deleteByMeetupId(Long meetupId);
}
