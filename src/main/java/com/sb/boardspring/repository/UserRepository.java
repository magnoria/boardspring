package com.sb.boardspring.repository;

import com.sb.boardspring.entity.User;
import com.sb.boardspring.entity.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByEmail(String email);
    Optional<User> findByEmail(String email);

    // 관리자 화면: 상태별 목록 (오래된 신청부터)
    List<User> findByStatusOrderByIdAsc(UserStatus status);

    // 관리자 화면: 전체 목록 (최근 가입부터)
    List<User> findAllByOrderByIdDesc();
}
