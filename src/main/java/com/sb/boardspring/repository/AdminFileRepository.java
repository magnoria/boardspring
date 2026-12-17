package com.sb.boardspring.repository;

import com.sb.boardspring.entity.AdminFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AdminFileRepository extends JpaRepository<AdminFile, Long> {
    List<AdminFile> findAllByOrderByIdDesc();
}
