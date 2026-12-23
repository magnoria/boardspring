package com.sb.boardspring.repository;

import com.sb.boardspring.entity.MeetupPhoto;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MeetupPhotoRepository extends JpaRepository<MeetupPhoto, Long> {
    @EntityGraph(attributePaths = "uploader")
    List<MeetupPhoto> findByMeetupIdOrderByIdAsc(Long meetupId);

    Optional<MeetupPhoto> findByIdAndMeetupId(Long id, Long meetupId);

    @Query("select p.storedName from MeetupPhoto p where p.meetup.id = :meetupId")
    List<String> findStoredNames(Long meetupId);

    long countByMeetupId(Long meetupId);

    // 목록 한 쪽의 사진 수와 대표 사진(첫 사진)을 한 번에: [meetupId, count, firstPhotoId]
    @Query("select p.meetup.id, count(p), min(p.id) from MeetupPhoto p where p.meetup.id in :ids group by p.meetup.id")
    List<Object[]> summarize(Collection<Long> ids);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from MeetupPhoto p where p.meetup.id = :meetupId")
    void deleteByMeetupId(Long meetupId);
}
