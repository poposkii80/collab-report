package com.collab.service;

import com.collab.common.BizException;
import com.collab.dto.AssigneeVO;
import com.collab.dto.TaskCreateRequest;
import com.collab.dto.TaskVO;
import com.collab.entity.*;
import com.collab.repository.CompanyRepository;
import com.collab.repository.ReportTaskRepository;
import com.collab.repository.TaskAssigneeRepository;
import com.collab.repository.UserRepository;
import com.collab.util.ExcelUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TaskService {

    private final ReportTaskRepository taskRepository;
    private final TaskAssigneeRepository assigneeRepository;
    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;

    @Value("${app.storage.dir}")
    private String storageDir;

    public TaskService(ReportTaskRepository taskRepository,
                       TaskAssigneeRepository assigneeRepository,
                       UserRepository userRepository,
                       CompanyRepository companyRepository) {
        this.taskRepository = taskRepository;
        this.assigneeRepository = assigneeRepository;
        this.userRepository = userRepository;
        this.companyRepository = companyRepository;
    }

    /** 创建任务（上传模板 + 选择填报人员 + 设置时间） */
    @Transactional
    public TaskVO createTask(TaskCreateRequest request, MultipartFile file, User creator) {
        ReportTask task = new ReportTask();
        task.setName(request.getName());
        task.setDescription(request.getDescription());
        task.setStartTime(request.getStartTime());
        task.setDeadline(request.getDeadline());
        task.setCreator(creator);

        if (file != null && !file.isEmpty()) {
            String originalName = file.getOriginalFilename();
            task.setTemplateFileName(originalName);
            String storedPath = saveFile(file, originalName);
            task.setTemplateFilePath(storedPath);
            // 解析模板表头 + 标题，供在线填报渲染与合并重建
            try {
                List<String> headers = ExcelUtil.readHeaders(file.getInputStream());
                task.setTemplateHeaders(ExcelUtil.toJson(headers));
                task.setTemplateTitle(ExcelUtil.readTitle(file.getInputStream()));
            } catch (Exception e) {
                // 表头解析失败不阻断任务创建
                task.setTemplateHeaders("[]");
            }
        }

        task = taskRepository.save(task);

        // 指派填报人员
        if (request.getAssigneeUserIds() == null || request.getAssigneeUserIds().isEmpty()) {
            throw new BizException("请选择填报人员");
        }
        for (Long uid : request.getAssigneeUserIds()) {
            User u = userRepository.findById(uid)
                    .orElseThrow(() -> new BizException("填报人员不存在"));
            if (u.getRole() != Role.BRANCH) {
                continue; // 仅分公司人员可被指派
            }
            TaskAssignee a = new TaskAssignee();
            a.setTask(task);
            a.setUser(u);
            assigneeRepository.save(a);
        }

        return toVO(task, creator);
    }

    /** 任务列表（总公司看全部，分公司看被指派的） */
    public List<TaskVO> listTasks(User currentUser) {
        List<ReportTask> tasks;
        if (currentUser.getRole() == Role.HQ) {
            tasks = taskRepository.findAllByOrderByCreatedAtDesc();
        } else {
            List<TaskAssignee> assigns = assigneeRepository.findByUserId(currentUser.getId());
            tasks = assigns.stream()
                    .map(TaskAssignee::getTask)
                    .distinct()
                    .collect(java.util.stream.Collectors.toList());
            tasks.sort((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()));
        }
        return tasks.stream()
                .map(t -> toVO(t, currentUser))
                .collect(java.util.stream.Collectors.toList());
    }

    /** 任务详情（含填报状态统计） */
    public TaskVO getTask(Long taskId, User currentUser) {
        ReportTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BizException("任务不存在"));
        return toVO(task, currentUser);
    }

    /** 转换为 VO，填充填报人员与统计；分公司用户仅能看到自己的填报记录 */
    private TaskVO toVO(ReportTask task, User currentUser) {
        TaskVO vo = TaskVO.from(task);
        // 表头为空时（旧数据或解析失败），从模板文件动态重新解析
        if (vo.getTemplateHeaders() == null || vo.getTemplateHeaders().isBlank()
                || "[]".equals(vo.getTemplateHeaders())) {
            vo.setTemplateHeaders(resolveTemplateHeaders(task));
        }
        List<TaskAssignee> assigns = assigneeRepository.findByTaskId(task.getId());
        List<AssigneeVO> assigneeVOs = new ArrayList<>();
        for (TaskAssignee a : assigns) {
            // 分公司用户只保留自己的记录
            if (currentUser.getRole() == Role.BRANCH && !a.getUser().getId().equals(currentUser.getId())) {
                continue;
            }
            AssigneeVO av = new AssigneeVO();
            av.setId(a.getId());
            av.setUserId(a.getUser().getId());
            av.setUsername(a.getUser().getUsername());
            av.setName(a.getUser().getName());
            av.setCompanyName(a.getUser().getCompany() != null ? a.getUser().getCompany().getName() : "");
            av.setSubmitted(a.isSubmitted());
            av.setSubmittedAt(a.getSubmittedAt());
            assigneeVOs.add(av);
        }
        vo.setAssignees(assigneeVOs);
        int total = assigneeVOs.size();
        int submitted = (int) assigneeVOs.stream().filter(AssigneeVO::isSubmitted).count();
        vo.setTotalCount(total);
        vo.setSubmittedCount(submitted);
        vo.setUnsubmittedCount(total - submitted);
        return vo;
    }

    /** 分公司提交填报数据（在线表格 JSON 数据 + 可选文件） */
    @Transactional
    public void submit(Long taskId, User user, MultipartFile file, String dataJson) {
        TaskAssignee assignee = assigneeRepository.findByTaskIdAndUserId(taskId, user.getId())
                .orElseThrow(() -> new BizException("您未被指派此任务"));
        ReportTask task = assignee.getTask();
        LocalDateTime now = LocalDateTime.now();
        if (task.getDeadline() != null && now.isAfter(task.getDeadline())) {
            throw new BizException("已过填报截止时间，无法提交");
        }
        // 在线表格数据
        if (dataJson != null && !dataJson.isBlank()) {
            assignee.setSubmissionJson(dataJson);
        }
        // 可选文件（作为附件/备份）
        if (file != null && !file.isEmpty()) {
            String storedPath = saveFile(file, user.getName() + "_" + file.getOriginalFilename());
            assignee.setSubmissionFilePath(storedPath);
        }
        assignee.setSubmitted(true);
        assignee.setSubmittedAt(now);
        assigneeRepository.save(assignee);
    }

    /** 批量合并下载已勾选的填报（优先 JSON 数据，兼容文件模式） */
    public byte[] mergeAndDownload(Long taskId, List<Long> assigneeIds) {
        ReportTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BizException("任务不存在"));
        // 表头：优先用数据库字段，为空则从模板文件动态解析
        List<String> headers = ExcelUtil.parseHeadersJson(task.getTemplateHeaders());
        if (headers.isEmpty()) {
            headers = ExcelUtil.parseHeadersJson(resolveTemplateHeaders(task));
        }
        String title = task.getTemplateTitle();
        if (title == null || title.trim().isEmpty()) {
            title = resolveTemplateTitle(task);
        }
        // 读取模板列宽（保持原布局）
        Map<Integer, Float> columnWidths = resolveTemplateColumnWidths(task);

        // 收集 JSON 数据模式的填报
        List<String> jsonCompanyNames = new ArrayList<>();
        List<List<List<String>>> jsonAllRows = new ArrayList<>();
        // 收集文件模式的填报
        List<InputStream> fileStreams = new ArrayList<>();
        List<String> fileCompanyNames = new ArrayList<>();

        for (Long aid : assigneeIds) {
            TaskAssignee a = assigneeRepository.findById(aid)
                    .orElseThrow(() -> new BizException("填报记录不存在"));
            if (!a.isSubmitted()) continue;
            String companyName = a.getUser().getCompany() != null
                    ? a.getUser().getCompany().getName()
                    : a.getUser().getName();

            if (a.getSubmissionJson() != null && !a.getSubmissionJson().isBlank()) {
                // JSON 数据模式
                List<List<String>> rows = ExcelUtil.parseMatrixJson(a.getSubmissionJson());
                jsonCompanyNames.add(companyName);
                jsonAllRows.add(rows);
            } else if (a.getSubmissionFilePath() != null) {
                // 文件模式
                Path p = Paths.get(a.getSubmissionFilePath());
                if (!Files.exists(p)) continue;
                try {
                    fileStreams.add(new FileInputStream(p.toFile()));
                    fileCompanyNames.add(companyName);
                } catch (FileNotFoundException e) {
                    throw new BizException("文件读取失败");
                }
            }
        }

        byte[] result;
        if (!jsonAllRows.isEmpty()) {
            result = ExcelUtil.mergeFromJson(headers, jsonCompanyNames, jsonAllRows, title, columnWidths);
        } else if (!fileStreams.isEmpty()) {
            result = ExcelUtil.mergeWorkbooks(fileStreams, fileCompanyNames);
            fileStreams.forEach(s -> { try { s.close(); } catch (IOException ignored) {} });
        } else {
            throw new BizException("所选单位均未提交有效数据");
        }
        return result;
    }

    /** 下载任务模板 */
    public byte[] downloadTemplate(Long taskId) {
        ReportTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BizException("任务不存在"));
        if (task.getTemplateFilePath() == null) {
            throw new BizException("该任务未上传模板");
        }
        Path p = Paths.get(task.getTemplateFilePath());
        try {
            return Files.readAllBytes(p);
        } catch (IOException e) {
            throw new BizException("模板文件读取失败");
        }
    }

    /** 获取分公司人员列表（供总公司选择） */
    public List<User> listBranchUsers() {
        return userRepository.findAll().stream()
                .filter(u -> u.getRole() == Role.BRANCH)
                .collect(java.util.stream.Collectors.toList());
    }

    /** 获取当前用户在指定任务下的填报数据（JSON，供前端回显） */
    public String getMySubmissionData(Long taskId, User user) {
        TaskAssignee a = assigneeRepository.findByTaskIdAndUserId(taskId, user.getId())
                .orElseThrow(() -> new BizException("您未被指派此任务"));
        return a.getSubmissionJson();
    }

    /**
     * 获取指定填报人的数据（供总公司预览），返回表头 + 二维数据。
     * 仅总公司可查看。
     */
    public java.util.Map<String, Object> getAssigneeSubmission(Long taskId, Long assigneeId, User currentUser) {
        if (currentUser.getRole() != Role.HQ) {
            throw new BizException("仅总公司可查看填报数据");
        }
        ReportTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BizException("任务不存在"));
        TaskAssignee a = assigneeRepository.findById(assigneeId)
                .orElseThrow(() -> new BizException("填报记录不存在"));
        if (!a.getTask().getId().equals(taskId)) {
            throw new BizException("填报记录不属于该任务");
        }
        List<String> headers = ExcelUtil.parseHeadersJson(task.getTemplateHeaders());
        if (headers.isEmpty()) {
            headers = ExcelUtil.parseHeadersJson(resolveTemplateHeaders(task));
        }
        List<List<String>> rows = ExcelUtil.parseMatrixJson(a.getSubmissionJson());
        java.util.Map<String, Object> result = new java.util.HashMap<>();
        result.put("headers", headers);
        result.put("rows", rows);
        result.put("companyName", a.getUser().getCompany() != null
                ? a.getUser().getCompany().getName() : a.getUser().getName());
        result.put("submitted", a.isSubmitted());
        result.put("submittedAt", a.getSubmittedAt() != null ? a.getSubmittedAt().toString() : null);
        return result;
    }

    public List<Company> listCompanies() {
        return companyRepository.findAll();
    }

    /** 从模板文件动态解析表头（用于旧数据回填或解析失败兜底） */
    private String resolveTemplateHeaders(ReportTask task) {
        if (task.getTemplateFilePath() == null) return "[]";
        Path p = Paths.get(task.getTemplateFilePath());
        if (!Files.exists(p)) return "[]";
        try (InputStream in = Files.newInputStream(p)) {
            List<String> headers = ExcelUtil.readHeaders(in);
            return ExcelUtil.toJson(headers);
        } catch (Exception e) {
            return "[]";
        }
    }

    /** 从模板文件动态解析标题（用于旧数据回填） */
    private String resolveTemplateTitle(ReportTask task) {
        if (task.getTemplateFilePath() == null) return "";
        Path p = Paths.get(task.getTemplateFilePath());
        if (!Files.exists(p)) return "";
        try (InputStream in = Files.newInputStream(p)) {
            return ExcelUtil.readTitle(in);
        } catch (Exception e) {
            return "";
        }
    }

    /** 从模板文件读取列宽（保持原布局） */
    private Map<Integer, Float> resolveTemplateColumnWidths(ReportTask task) {
        if (task.getTemplateFilePath() == null) return new java.util.HashMap<>();
        Path p = Paths.get(task.getTemplateFilePath());
        if (!Files.exists(p)) return new java.util.HashMap<>();
        try (InputStream in = Files.newInputStream(p)) {
            return ExcelUtil.readColumnWidths(in);
        } catch (Exception e) {
            return new java.util.HashMap<>();
        }
    }

    /** 保存上传文件，返回存储路径 */
    private String saveFile(MultipartFile file, String originalName) {
        try {
            Path dir = Paths.get(storageDir);
            Files.createDirectories(dir);
            String ext = "";
            if (originalName != null && originalName.contains(".")) {
                ext = originalName.substring(originalName.lastIndexOf("."));
            }
            String fileName = UUID.randomUUID().toString().substring(0, 8) + ext;
            Path target = dir.resolve(fileName);
            file.transferTo(target.toFile());
            return target.toAbsolutePath().toString();
        } catch (IOException e) {
            throw new BizException("文件保存失败：" + e.getMessage());
        }
    }
}
