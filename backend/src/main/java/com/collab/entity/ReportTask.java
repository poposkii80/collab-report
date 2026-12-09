package com.collab.entity;

import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "report_task")
public class ReportTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 任务名称 */
    @Column(nullable = false)
    private String name;

    /** 任务说明 */
    @Column(length = 2000)
    private String description;

    /** 原模板 Excel 文件名 */
    private String templateFileName;

    /** 模板文件存储路径 */
    private String templateFilePath;

    /** 模板表头 JSON（["列1","列2",...]），用于在线表格渲染与合并重建 */
    @Column(columnDefinition = "TEXT")
    private String templateHeaders;

    /** 模板标题行（如「平台使用问题收集」，可能为空） */
    @Column(length = 500)
    private String templateTitle;

    /** 填写开始时间 */
    private LocalDateTime startTime;

    /** 填写截止时间 */
    private LocalDateTime deadline;

    /** 创建人（总公司用户） */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "creator_id")
    private User creator;

    /** 任务状态 */
    @Enumerated(EnumType.STRING)
    private TaskStatus status = TaskStatus.PUBLISHED;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt = LocalDateTime.now();
}
