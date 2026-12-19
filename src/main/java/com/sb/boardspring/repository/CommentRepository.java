package com.sb.boardspring.repository;

import com.sb.boardspring.entity.Comment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    @EntityGraph(attributePaths = "post")
    List<Comment> findByUserIdOrderByCreatedAtDesc(Long userId);

    // 작성자 이름까지 한 번에 (댓글마다 users 를 따로 조회하지 않게)
    @EntityGraph(attributePaths = "user")
    List<Comment> findByPostIdOrderByIdAsc(Long postId);

    long countByPostId(Long postId);

    // 글을 지울 때 댓글 먼저 (로컬 H2 는 ON DELETE CASCADE 가 없으므로 코드에서도)
    @Modifying
    @Query("delete from Comment c where c.post.id = :postId")
    int deleteByPostId(@Param("postId") Long postId);
}
