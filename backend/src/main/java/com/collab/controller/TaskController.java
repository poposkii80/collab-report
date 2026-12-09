package com.collab.controller;

import com.collab.common.ApiResponse;
import com.collab.common.BizException;
import com.collab.dto.TaskCreateRequest;
import com.collab.dto.TaskVO;
import com.collab.entity.Company;
import com.collab.entity.User;
import com.collab.service.TaskService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    /** 创建任务（multipart 上传模板 excel + 表单字段） */
    @PostMapping
    public ApiResponse<TaskVO> create(
            @RequestParam("name") String name,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "startTime", required = false) String startTime,
            @RequestParam(value = "deadline", required = false) String deadline,
            @RequestParam(value = "assigneeUserIds") String assigneeUserIds,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @AuthenticationPrincipal User creator) {

        TaskCreateRequest req = new TaskCreateRequest();
        req.setName(name);
        req.setDescription(description);
        req.setStartTime(parseTime(startTime));
        req.setDeadline(parseTime(deadline));
        req.setAssigneeUserIds(parseIds(assigneeUserIds));
        return ApiResponse.ok(taskService.createTask(req, file, creator));
    }

    /** 任务列表 */
    @GetMapping
    public ApiResponse<List<TaskVO>> list(@AuthenticationPrincipal User user) {
        return ApiResponse.ok(taskService.listTasks(user));
    }

    /** 任务详情 */
    @GetMapping("/{id}")
    public ApiResponse<TaskVO> detail(@PathVariable Long id,
                                      @AuthenticationPrincipal User user) {
        return ApiResponse.ok(taskService.getTask(id, user));
    }

    /** 分公司提交填报（在线表格数据 dataJson + 可选文件） */
    @PostMapping("/{id}/submit")
    public ApiResponse<Void> submit(@PathVariable Long id,
                                    @RequestParam(value = "file", required = false) MultipartFile file,
                                    @RequestParam(value = "dataJson", required = false) String dataJson,
                                    @AuthenticationPrincipal User user) {
        taskService.submit(id, user, file, dataJson);
        return ApiResponse.ok();
    }

    /** 获取当前用户在该任务的填报数据（回显） */
    @GetMapping("/{id}/my-submission")
    public ApiResponse<String> mySubmission(@PathVariable Long id,
                                            @AuthenticationPrincipal User user) {
        return ApiResponse.ok(taskService.getMySubmissionData(id, user));
    }

    /** 获取指定填报人的数据（供总公司预览） */
    @GetMapping("/{id}/submission/{assigneeId}")
    public ApiResponse<java.util.Map<String, Object>> assigneeSubmission(@PathVariable Long id,
                                                                         @PathVariable Long assigneeId,
                                                                         @AuthenticationPrincipal User user) {
        return ApiResponse.ok(taskService.getAssigneeSubmission(id, assigneeId, user));
    }

    /** 批量合并下载（POST 提交勾选的 assignee id） */
    @PostMapping("/{id}/merge")
    public ResponseEntity<byte[]> merge(@PathVariable Long id,
                                        @RequestBody List<Long> assigneeIds) {
        byte[] data = taskService.mergeAndDownload(id, assigneeIds);
        String fileName = "合并填报结果_" + id + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + URLEncoder.encode(fileName, StandardCharsets.UTF_8))
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }

    /** 下载模板 */
    @GetMapping("/{id}/template")
    public ResponseEntity<byte[]> downloadTemplate(@PathVariable Long id) {
        byte[] data = taskService.downloadTemplate(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + URLEncoder.encode("template.xlsx", StandardCharsets.UTF_8))
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }

    /** 分公司人员列表（供总公司选择填报人员） */
    @GetMapping("/branch-users")
    public ApiResponse<List<User>> branchUsers() {
        return ApiResponse.ok(taskService.listBranchUsers());
    }

    @GetMapping("/companies")
    public ApiResponse<List<Company>> companies() {
        return ApiResponse.ok(taskService.listCompanies());
    }

    private java.time.LocalDateTime parseTime(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return java.time.LocalDateTime.parse(s.replace(" ", "T"));
        } catch (Exception e) {
            throw new BizException("时间格式错误：" + s);
        }
    }

    private List<Long> parseIds(String s) {
        if (s == null || s.isBlank()) return List.of();
        try {
            return java.util.Arrays.stream(s.split(","))
                    .map(String::trim)
                    .filter(x -> !x.isEmpty())
                    .map(Long::valueOf)
                    .toList();
        } catch (Exception e) {
            throw new BizException("人员 id 格式错误");
        }
    }
}
