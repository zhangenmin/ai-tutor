package com.aitutor.learning.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.common.api.PageResponse;
import com.aitutor.learning.dto.StudentQuestionVo;
import com.aitutor.learning.service.StudentQuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生端题库只读接口。
 * <p>仅允许学生角色访问，只返回当前租户已发布题目的脱敏内容，不包含答案、解析与正确性标记。
 */
@RestController
@RequestMapping("/api/student/questions")
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "题库（学生端）", description = "已发布题目只读查询，响应不包含答案、解析与评分标准")
@SecurityRequirement(name = "bearerAuth")
public class StudentQuestionController {

    private final StudentQuestionService studentQuestionService;

    public StudentQuestionController(StudentQuestionService studentQuestionService) {
        this.studentQuestionService = studentQuestionService;
    }

    @GetMapping
    @Operation(summary = "分页查询已发布题目（学生端）",
            description = "仅返回当前租户已发布题目的当前发布版本；支持关键字、科目、题型、难度、年级、知识点筛选")
    public ApiResponse<PageResponse<StudentQuestionVo>> page(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "关键字：题目编码 / 题干") @RequestParam(required = false) String keyword,
            @Parameter(description = "科目 ID") @RequestParam(required = false) Long subjectId,
            @Parameter(description = "题型：SINGLE_CHOICE/MULTIPLE_CHOICE/TRUE_FALSE/FILL_BLANK/SHORT_ANSWER")
            @RequestParam(required = false) String questionType,
            @Parameter(description = "难度：1-5") @RequestParam(required = false) Integer difficulty,
            @Parameter(description = "年级：1-12") @RequestParam(required = false) Integer grade,
            @Parameter(description = "知识点 ID") @RequestParam(required = false) Long knowledgePointId) {
        return ApiResponse.success(studentQuestionService.page(
                page, size, keyword, subjectId, questionType, difficulty, grade, knowledgePointId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询已发布题目详情（学生端）",
            description = "仅返回已发布题目当前生效版本；草稿、归档、已删除或跨租户题目统一返回 404")
    public ApiResponse<StudentQuestionVo> getById(@PathVariable Long id) {
        return ApiResponse.success(studentQuestionService.getById(id));
    }
}
