package com.collab.dto;

import com.collab.entity.ReportTask;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
public class TaskVO {
    private Long id;
    private String name;
    private String description;
    private String templateFileName;
    private String templateHeaders;
    private String status;
    private LocalDateTime startTime;
    private LocalDateTime deadline;
    private LocalDateTime createdAt;
    private String creatorName;
    private int totalCount;
    private int submittedCount;
    private int unsubmittedCount;
    private List<AssigneeVO> assignees;

    public static TaskVO from(ReportTask t) {
        TaskVO vo = new TaskVO();
        vo.id = t.getId();
        vo.name = t.getName();
        vo.description = t.getDescription();
        vo.templateFileName = t.getTemplateFileName();
        vo.templateHeaders = t.getTemplateHeaders();
        vo.status = t.getStatus().name();
        vo.startTime = t.getStartTime();
        vo.deadline = t.getDeadline();
        vo.createdAt = t.getCreatedAt();
        if (t.getCreator() != null) {
            vo.creatorName = t.getCreator().getName();
        }
        return vo;
    }
}
