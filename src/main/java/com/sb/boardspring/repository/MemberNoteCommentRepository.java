package com.sb.boardspring.repository;

import com.sb.boardspring.entity.MemberNoteComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface MemberNoteCommentRepository extends JpaRepository<MemberNoteComment, Long> {
    @Query("select c from MemberNoteComment c join fetch c.author where c.note.id = :noteId order by c.id asc")
    List<MemberNoteComment> findByNoteIdWithAuthor(@Param("noteId") Long noteId);
    Optional<MemberNoteComment> findByIdAndNoteId(Long id, Long noteId);
}
