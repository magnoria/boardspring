package com.sb.boardspring.repository;

import com.sb.boardspring.entity.Post;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PostRepository extends JpaRepository<Post, Long> {
    java.util.List<Post> findByUserIdOrderByIdDesc(Long userId);

    // 목록은 작성자 이름도 보여 주므로 글과 함께 읽는다 (글마다 users 를 따로 조회하지 않게)
    @Override
    @EntityGraph(attributePaths = "user")
    Page<Post> findAll(Pageable pageable);
    @EntityGraph(attributePaths = "user")
    Page<Post> findByUser_NameContainingIgnoreCase(String name, Pageable pageable);
    @EntityGraph(attributePaths = "user")
    Page<Post> findByContentContainingIgnoreCase(String content, Pageable pageable);
    @EntityGraph(attributePaths = "user")
    Page<Post> findByTitleContainingIgnoreCase(String title, Pageable pageable);
    @EntityGraph(attributePaths = "user")
    java.util.List<Post> findByIdIn(java.util.Collection<Long> ids);

    // 여러 명이 동시에 봐도 빠지지 않게 DB 에서 바로 1을 더한다
    @Modifying(clearAutomatically = true)
    @Query("update Post p set p.viewCount = p.viewCount + 1 where p.id = :id")
    int addView(Long id);

    @Query("select p.viewCount from Post p where p.id = :id")
    long viewCountOf(Long id);
}
