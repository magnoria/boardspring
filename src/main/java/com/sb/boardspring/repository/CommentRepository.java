package com.sb.boardspring.repository;

import com.sb.boardspring.entity.Comment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    @EntityGraph(attributePaths = "post")
    List<Comment> findByUserIdAndDeletedFalseOrderByCreatedAtDesc(Long userId);

    // 작성자 이름까지 한 번에 (댓글마다 users 를 따로 조회하지 않게)
    @EntityGraph(attributePaths = "user")
    List<Comment> findByPostIdOrderByIdAsc(Long postId);

    // 목록 한 쪽의 글들 댓글 수를 한 번에: [postId, count]  (글마다 따로 세지 않게)
    @Query("select c.post.id, count(c) from Comment c where c.post.id in :postIds and c.deleted = false group by c.post.id")
    List<Object[]> countByPostIds(@Param("postIds") Collection<Long> postIds);

    // 답글이면 맨 위 댓글의 id, 댓글이면 자기 id
    @Query("select coalesce(p.id, c.id) from Comment c left join c.parent p where c.id = :id")
    Optional<Long> findRootId(Long id);

    // 한 묶음(댓글 + 답글)에 답글 달기와 삭제를 하나씩 처리한다 → 답글이 달리는 순간 댓글이 사라지지 않게
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Comment c where c.id = :id")
    Optional<Comment> findByIdForUpdate(Long id);

    boolean existsByParentId(Long parentId);

    // 답글이 댓글을 가리키므로 답글부터 지운다
    @Modifying
    @Query("delete from Comment c where c.post.id = :postId and c.parent is not null")
    int deleteRepliesByPostId(@Param("postId") Long postId);

    // 글을 지울 때 댓글 먼저 (로컬 H2 는 ON DELETE CASCADE 가 없으므로 코드에서도)
    @Modifying
    @Query("delete from Comment c where c.post.id = :postId")
    int deleteByPostId(@Param("postId") Long postId);
}
