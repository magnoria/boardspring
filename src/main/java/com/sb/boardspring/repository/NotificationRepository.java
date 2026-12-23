package com.sb.boardspring.repository;

import com.sb.boardspring.entity.Notification;
import com.sb.boardspring.entity.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    Page<Notification> findByRecipientId(Long recipientId, Pageable pageable);
    long countByRecipientIdAndReadAtIsNull(Long recipientId);
    Optional<Notification> findByIdAndRecipientId(Long id, Long recipientId);

    // 원본(댓글·글·일정)이 지워지거나 새 알림으로 바뀔 때 옛 알림을 정리한다
    @Modifying(flushAutomatically = true)
    @Query("delete from Notification n where n.type = :type and n.sourceId = :sourceId")
    void deleteBySource(NotificationType type, Long sourceId);

    @Modifying(flushAutomatically = true)
    @Query("delete from Notification n where n.type in :types and n.targetId = :targetId")
    void deleteByTarget(Collection<NotificationType> types, Long targetId);

    @Modifying
    @Query("update Notification n set n.readAt = :readAt where n.recipient.id = :recipientId and n.readAt is null")
    int markAllRead(@Param("recipientId") Long recipientId, @Param("readAt") Instant readAt);
}
