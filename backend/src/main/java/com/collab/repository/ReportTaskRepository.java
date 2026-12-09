package com.collab.repository;

import com.collab.entity.ReportTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReportTaskRepository extends JpaRepository<ReportTask, Long> {
    List<ReportTask> findAllByOrderByCreatedAtDesc();
}
