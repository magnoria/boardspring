package com.sb.boardspring.repository;

import com.sb.boardspring.entity.Post;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface PostRepository extends JpaRepository<Post, Long> {
    java.util.List<Post> findByUserIdOrderByIdDesc(Long userId);
    Page<Post> findByUser_NameContainingIgnoreCase(String name, Pageable pageable);
    Page<Post> findByContentContainingIgnoreCase(String content, Pageable pageable);
}
