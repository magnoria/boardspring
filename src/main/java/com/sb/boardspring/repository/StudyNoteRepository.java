package com.sb.boardspring.repository;

import com.sb.boardspring.entity.StudyNote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

public interface StudyNoteRepository extends JpaRepository<StudyNote, Long> {
    interface Summary {
        Long getId();
        String getTitle();
        String getTopic();
        Instant getUpdatedAt();
    }

    @Query("select distinct n from StudyNote n left join n.tags t where " +
            "(:query = '' or lower(n.title) like :pattern or lower(n.topic) like :pattern " +
            "or lower(n.body) like :pattern or lower(t) like :pattern) " +
            "order by n.updatedAt desc, n.id desc")
    List<StudyNote> search(@Param("query") String query, @Param("pattern") String pattern);

    @Query("select distinct n from StudyNote n join n.tags tag where tag = :tag order by n.updatedAt desc, n.id desc")
    List<StudyNote> findByTag(@Param("tag") String tag, Pageable pageable);

    List<StudyNote> findDistinctByFiles_Id(Long fileId);
}
