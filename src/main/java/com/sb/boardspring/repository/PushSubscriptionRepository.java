package com.sb.boardspring.repository;

import com.sb.boardspring.entity.PushSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {
    Optional<PushSubscription> findByEndpoint(String endpoint);
    List<PushSubscription> findByUserIdOrderByIdAsc(Long userId);

    @Query("select distinct s.user.id from PushSubscription s")
    Set<Long> findUserIds();

    // 거절된 회원에게는 보내지 않는다
    @Query("select s from PushSubscription s where s.user.id = :userId and s.user.status = com.sb.boardspring.entity.UserStatus.APPROVED")
    List<PushSubscription> findSendable(Long userId);

    @Modifying
    @Transactional
    @Query("delete from PushSubscription s where s.user.id = :userId")
    void deleteByUser(Long userId);

    @Modifying
    @Transactional
    @Query("delete from PushSubscription s where s.id = :id")
    void deleteDevice(Long id);
}
