package com.sb.boardspring.repository;

import com.sb.boardspring.entity.Notice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NoticeRepository extends JpaRepository<Notice, Long> {
    // 최신 공지가 위로
    List<Notice> findAllByOrderByIdDesc();
}
