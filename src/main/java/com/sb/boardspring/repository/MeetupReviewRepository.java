package com.sb.boardspring.repository;

import com.sb.boardspring.entity.MeetupReview;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface MeetupReviewRepository extends JpaRepository<MeetupReview, Long> {
    @EntityGraph(attributePaths = "user")
    List<MeetupReview> findByMeetupIdOrderByIdAsc(Long meetupId);

    Optional<MeetupReview> findByMeetupIdAndUserId(Long meetupId, Long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from MeetupReview r where r.meetup.id = :meetupId")
    void deleteByMeetupId(Long meetupId);
}
