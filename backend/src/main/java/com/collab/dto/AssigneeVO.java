package com.collab.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 填报人员信息及提交状态
 */
@Getter
@Setter
public class AssigneeVO {
    private Long id;
    private Long userId;
    private String username;
    private String name;
    private String companyName;
    private boolean submitted;
    private LocalDateTime submittedAt;
}
