package com.collab.repository;

import com.collab.entity.TaskAssignee;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TaskAssigneeRepository extends JpaRepository<TaskAssignee, Long> {
    List<TaskAssignee> findByTaskId(Long taskId);
    List<TaskAssignee> findByUserId(Long userId);
    Optional<TaskAssignee> findByTaskIdAndUserId(Long taskId, Long userId);
    long countByTaskIdAndSubmittedTrue(Long taskId);
    long countByTaskId(Long taskId);
}
