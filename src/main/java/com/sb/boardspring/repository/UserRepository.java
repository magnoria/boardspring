package com.sb.boardspring.repository;

import com.sb.boardspring.entity.User;
import com.sb.boardspring.entity.UserRole;
import com.sb.boardspring.entity.UserStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByEmail(String email);
    Optional<User> findByEmail(String email);

    // 토큰 갱신: 같은 회원의 갱신·로그아웃이 동시에 와도 하나씩 처리되도록 행을 잠그고 읽는다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(Long id);

    // 로그아웃: 저장된 해시가 이 토큰의 것일 때만 지운다 (확인과 삭제를 한 문장으로)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update User u set u.refreshTokenHash = null, u.refreshTokenExpiresAt = null "
            + "where u.id = :id and u.refreshTokenHash = :hash")
    int clearRefreshToken(Long id, String hash);

    // 관리자 화면: 상태별 목록 (오래된 신청부터)
    List<User> findByStatusOrderByIdAsc(UserStatus status);

    // 가입 신청 알림을 받을 관리자
    List<User> findByRoleAndStatus(UserRole role, UserStatus status);

    // 관리자 화면: 전체 목록 (최근 가입부터)
    List<User> findAllByOrderByIdDesc();
}
