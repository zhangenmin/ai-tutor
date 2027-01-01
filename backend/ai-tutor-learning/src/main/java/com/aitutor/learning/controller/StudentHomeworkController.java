package com.aitutor.learning.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.common.api.PageResponse;
import com.aitutor.learning.dto.HomeworkSubmitRequest;
import com.aitutor.learning.dto.StudentHomeworkDetailVo;
import com.aitutor.learning.dto.StudentHomeworkListVo;
import com.aitutor.learning.service.StudentHomeworkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生端作业接口。
 * <p>仅允许学生角色访问；通过当前登录账号关联的学生档案识别本人，只返回本人作业与提交，
 * 响应不包含题库参考答案、解析、评分标准或正确性标记。
 */
@RestController
@RequestMapping("/api/student/homeworks")
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "作业（学生端）", description = "查看本人作业、一次性提交作答与查看人工批改结果（脱敏）")
@SecurityRequirement(name = "bearerAuth")
public class StudentHomeworkController {

    private final StudentHomeworkService studentHomeworkService;

    public StudentHomeworkController(StudentHomeworkService studentHomeworkService) {
        this.studentHomeworkService = studentHomeworkService;
    }

    @GetMapping
    @Operation(summary = "分页查询我的作业（学生端）",
            description = "按提交记录返回已分配作业及个人提交状态；支持按提交状态筛选；账号未关联学生档案返回 403")
    public ApiResponse<PageResponse<StudentHomeworkListVo>> page(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "我的提交状态：PENDING_SUBMIT/PENDING_GRADE/GRADED")
            @RequestParam(required = false) String status) {
        return ApiResponse.success(studentHomeworkService.page(page, size, status));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询我的作业详情（学生端）",
            description = "返回脱敏题目与本人提交/批改结果；未分配、草稿或跨租户作业统一 404")
    public ApiResponse<StudentHomeworkDetailVo> getById(@PathVariable Long id) {
        return ApiResponse.success(studentHomeworkService.getById(id));
    }

    @PostMapping("/{id}/submit")
    @Operation(summary = "提交作业（学生端）",
            description = "仅本人待提交且未截止/未关闭的作业可提交；未包含的题目按未作答保存；重复提交返回 409")
    public ApiResponse<StudentHomeworkDetailVo> submit(@PathVariable Long id,
                                                       @Valid @RequestBody HomeworkSubmitRequest request) {
        return ApiResponse.success(studentHomeworkService.submit(id, request));
    }
}
