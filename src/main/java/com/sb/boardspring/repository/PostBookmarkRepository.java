package com.sb.boardspring.repository;

import com.sb.boardspring.entity.PostBookmark;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import java.util.List;

public interface PostBookmarkRepository extends JpaRepository<PostBookmark, Long> {
    boolean existsByPostIdAndUserId(Long postId, Long userId);
    long deleteByPostIdAndUserId(Long postId, Long userId);
    @Modifying int deleteByPostId(Long postId);
    List<PostBookmark> findByUserIdOrderByCreatedAtDesc(Long userId);
}
