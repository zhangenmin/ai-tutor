package com.aitutor.learning.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.common.api.PageResponse;
import com.aitutor.learning.dto.QuestionCreateRequest;
import com.aitutor.learning.dto.QuestionDetailVo;
import com.aitutor.learning.dto.QuestionListVo;
import com.aitutor.learning.dto.QuestionUpdateRequest;
import com.aitutor.learning.dto.QuestionVersionSummaryVo;
import com.aitutor.learning.service.QuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 教师端题库管理接口。
 * <p>仅租户管理员与教师角色可访问；返回内容包含答案、解析与评分标准，禁止向学生端开放。
 */
@RestController
@RequestMapping("/api/questions")
@PreAuthorize("hasAnyRole('TENANT_ADMIN', 'TEACHER')")
@Tag(name = "题库管理（教师端）", description = "题目 CRUD、版本历史、发布/归档与删除保护，数据按当前登录租户自动隔离")
@SecurityRequirement(name = "bearerAuth")
public class QuestionController {

    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }

    @GetMapping
    @Operation(summary = "分页查询题目列表（教师端）",
            description = "支持关键字（编码/题干）、科目、题型、难度、年级、状态、知识点筛选；列表不返回答案与解析")
    public ApiResponse<PageResponse<QuestionListVo>> page(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "关键字：题目编码 / 题干") @RequestParam(required = false) String keyword,
            @Parameter(description = "科目 ID") @RequestParam(required = false) Long subjectId,
            @Parameter(description = "题型：SINGLE_CHOICE/MULTIPLE_CHOICE/TRUE_FALSE/FILL_BLANK/SHORT_ANSWER")
            @RequestParam(required = false) String questionType,
            @Parameter(description = "难度：1-5") @RequestParam(required = false) Integer difficulty,
            @Parameter(description = "年级：1-12") @RequestParam(required = false) Integer grade,
            @Parameter(description = "题目状态：DRAFT/PUBLISHED/ARCHIVED") @RequestParam(required = false) String status,
            @Parameter(description = "知识点 ID") @RequestParam(required = false) Long knowledgePointId) {
        return ApiResponse.success(questionService.page(
                page, size, keyword, subjectId, questionType, difficulty, grade, status, knowledgePointId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询题目详情（教师端）",
            description = "返回最新工作版本（有草稿取草稿，否则取最新已发布/归档版本），包含选项、答案、解析、评分标准与知识点")
    public ApiResponse<QuestionDetailVo> getById(@PathVariable Long id) {
        return ApiResponse.success(questionService.getById(id));
    }

    @PostMapping
    @Operation(summary = "新增题目", description = "创建题目及 v1 草稿版本；题目编码租户内唯一且创建后不可修改")
    public ApiResponse<QuestionDetailVo> create(@Valid @RequestBody QuestionCreateRequest request) {
        return ApiResponse.success(questionService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新题目内容",
            description = "最新版本为草稿时原地更新；已发布题目会自动创建新的草稿版本，原已发布版本保持不变")
    public ApiResponse<QuestionDetailVo> update(@PathVariable Long id,
                                                @Valid @RequestBody QuestionUpdateRequest request) {
        return ApiResponse.success(questionService.update(id, request));
    }

    @PostMapping("/{id}/publish")
    @Operation(summary = "发布最新草稿", description = "草稿版本变为已发布，原已发布版本自动归档并保留")
    public ApiResponse<QuestionDetailVo> publish(@PathVariable Long id) {
        return ApiResponse.success(questionService.publish(id));
    }

    @PostMapping("/{id}/archive")
    @Operation(summary = "归档已发布题目", description = "已发布版本归档，未发布草稿逻辑删除；归档后只读保留")
    public ApiResponse<QuestionDetailVo> archive(@PathVariable Long id) {
        return ApiResponse.success(questionService.archive(id));
    }

    @GetMapping("/{id}/versions")
    @Operation(summary = "查询题目版本历史", description = "按版本号倒序返回版本摘要（不返回答案与解析）")
    public ApiResponse<List<QuestionVersionSummaryVo>> listVersions(@PathVariable Long id) {
        return ApiResponse.success(questionService.listVersions(id));
    }

    @GetMapping("/{id}/versions/{versionNo}")
    @Operation(summary = "查询指定历史版本完整详情", description = "返回该版本完整内容与答案，供教师查看历史版本")
    public ApiResponse<QuestionDetailVo> getVersion(@PathVariable Long id, @PathVariable Integer versionNo) {
        return ApiResponse.success(questionService.getVersion(id, versionNo));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除题目", description = "逻辑删除题目及其版本、选项、答案与知识点关联；被作业引用等扩展点命中时返回 409")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        questionService.delete(id);
        return ApiResponse.success();
    }
}
