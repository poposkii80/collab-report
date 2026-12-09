package com.collab.entity;

import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;

/**
 * 任务与填报人员的关联（下发给某个分公司人员的记录）
 */
@Getter
@Setter
@Entity
@Table(name = "task_assignee",
        uniqueConstraints = @UniqueConstraint(columnNames = {"task_id", "user_id"}))
public class TaskAssignee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "task_id", nullable = false)
    private ReportTask task;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 是否已提交 */
    private boolean submitted = false;

    /** 提交时间 */
    private LocalDateTime submittedAt;

    /** 提交数据文件路径（已填写 excel） */
    private String submissionFilePath;

    /** 提交数据 JSON（可选，便于合并） */
    @Column(columnDefinition = "TEXT")
    private String submissionJson;
}
