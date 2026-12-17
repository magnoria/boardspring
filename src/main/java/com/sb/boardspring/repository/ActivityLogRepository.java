package com.sb.boardspring.repository;

import com.sb.boardspring.entity.ActivityLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

// JpaSpecificationExecutor: 조건(분류·종류·이름)을 있는 것만 골라 붙여 검색하기 위해
public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long>, JpaSpecificationExecutor<ActivityLog> {

    @Modifying
    @Query("delete from ActivityLog a where a.createdAt < :before")
    int deleteOlderThan(@Param("before") LocalDateTime before);
}
