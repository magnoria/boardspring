package com.sb.boardspring.repository;

import com.sb.boardspring.entity.SavedSharedNote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface SavedSharedNoteRepository extends JpaRepository<SavedSharedNote, Long> {
    @Query("select s from SavedSharedNote s join fetch s.note n join fetch n.user where s.user.id = :userId and n.shared = true order by s.savedAt desc")
    List<SavedSharedNote> findVisibleByUserId(@Param("userId") Long userId);
    boolean existsByNoteIdAndUserId(Long noteId, Long userId);
    void deleteByNoteIdAndUserId(Long noteId, Long userId);
}
