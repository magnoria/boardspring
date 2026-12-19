package com.sb.boardspring.repository;

import com.sb.boardspring.entity.PostReaction;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PostReactionRepository extends JpaRepository<PostReaction, Long> {
    List<PostReaction> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<PostReaction> findByPostIdAndUserId(Long postId, Long userId);

    // 글 하나의 반응 종류별 개수: [type, count]
    @Query("select r.type, count(r) from PostReaction r where r.post.id = :postId group by r.type")
    List<Object[]> countByType(@Param("postId") Long postId);

    // 목록 한 쪽의 글들 반응 수를 한 번에: [postId, count]  (글마다 따로 세지 않게)
    @Query("select r.post.id, count(r) from PostReaction r where r.post.id in :postIds group by r.post.id")
    List<Object[]> countByPostIds(@Param("postIds") Collection<Long> postIds);

    // 인기글: since 이후 반응이 많은 글 순서, 같으면 최근에 반응 받은 글 먼저: [postId, count]
    @Query("select r.post.id, count(r) from PostReaction r where r.createdAt >= :since " +
            "group by r.post.id order by count(r) desc, max(r.id) desc")
    List<Object[]> findPopular(@Param("since") LocalDateTime since, Pageable pageable);

    // 글을 지울 때 반응 먼저 (로컬 H2 는 ON DELETE CASCADE 가 없으므로 코드에서도)
    @Modifying
    @Query("delete from PostReaction r where r.post.id = :postId")
    int deleteByPostId(@Param("postId") Long postId);
}
