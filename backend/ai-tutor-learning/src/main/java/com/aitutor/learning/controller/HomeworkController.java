package com.aitutor.learning.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.common.api.PageResponse;
import com.aitutor.learning.dto.HomeworkCreateRequest;
import com.aitutor.learning.dto.HomeworkDetailVo;
import com.aitutor.learning.dto.HomeworkGradeRequest;
import com.aitutor.learning.dto.HomeworkListVo;
import com.aitutor.learning.dto.HomeworkQuestionOptionVo;
import com.aitutor.learning.dto.HomeworkSubmissionDetailVo;
import com.aitutor.learning.dto.HomeworkSubmissionListVo;
import com.aitutor.learning.dto.HomeworkUpdateRequest;
import com.aitutor.learning.service.HomeworkService;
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
 * 教师端作业管理与人工批改接口。
 * <p>仅租户管理员与教师角色可访问；返回内容包含参考答案，禁止向学生端开放。
 */
@RestController
@RequestMapping("/api/homeworks")
@PreAuthorize("hasAnyRole('TENANT_ADMIN', 'TEACHER')")
@Tag(name = "作业管理与批改（教师端）",
        description = "作业布置、发布/关闭、学生提交进度与人工批改，数据按当前登录租户自动隔离")
@SecurityRequirement(name = "bearerAuth")
public class HomeworkController {

    private final HomeworkService homeworkService;

    public HomeworkController(HomeworkService homeworkService) {
        this.homeworkService = homeworkService;
    }

    @GetMapping
    @Operation(summary = "分页查询作业列表（教师端）",
            description = "支持关键字（编码/标题）、科目、状态筛选；返回题目数与学生提交进度统计")
    public ApiResponse<PageResponse<HomeworkListVo>> page(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "关键字：作业编码 / 作业标题") @RequestParam(required = false) String keyword,
            @Parameter(description = "科目 ID") @RequestParam(required = false) Long subjectId,
            @Parameter(description = "作业状态：DRAFT/PUBLISHED/CLOSED") @RequestParam(required = false) String status) {
        return ApiResponse.success(homeworkService.page(page, size, keyword, subjectId, status));
    }

    @GetMapping("/question-options")
    @Operation(summary = "查询可布置的已发布题目",
            description = "仅返回当前租户已发布题目的当前发布版本摘要；建议传入 subjectId 限定科目，最多返回 200 条")
    public ApiResponse<List<HomeworkQuestionOptionVo>> questionOptions(
            @Parameter(description = "科目 ID") @RequestParam(required = false) Long subjectId,
            @Parameter(description = "关键字：题目编码 / 题干") @RequestParam(required = false) String keyword) {
        return ApiResponse.success(homeworkService.listQuestionOptions(subjectId, keyword));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询作业详情（教师端）",
            description = "返回作业信息、绑定版本的题目内容与参考答案、学生提交进度统计；跨租户或不存在统一 404")
    public ApiResponse<HomeworkDetailVo> getById(@PathVariable Long id) {
        return ApiResponse.success(homeworkService.getById(id));
    }

    @PostMapping
    @Operation(summary = "新建作业草稿",
            description = "题目必须为同科目已发布题目，绑定当前发布版本与分值；作业编码租户内唯一；发布前不生成学生提交记录")
    public ApiResponse<HomeworkDetailVo> create(@Valid @RequestBody HomeworkCreateRequest request) {
        return ApiResponse.success(homeworkService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新草稿作业",
            description = "仅草稿可编辑；可修改标题、说明、截止时间与题目列表（移除的题目逻辑删除，重新加入自动恢复）")
    public ApiResponse<HomeworkDetailVo> update(@PathVariable Long id,
                                                @Valid @RequestBody HomeworkUpdateRequest request) {
        return ApiResponse.success(homeworkService.update(id, request));
    }

    @PostMapping("/{id}/publish")
    @Operation(summary = "发布作业",
            description = "锁定当前题目发布版本，并为当前租户全部在读学生生成待提交记录；已发布/已关闭不可重复发布")
    public ApiResponse<HomeworkDetailVo> publish(@PathVariable Long id) {
        return ApiResponse.success(homeworkService.publish(id));
    }

    @PostMapping("/{id}/close")
    @Operation(summary = "关闭作业", description = "仅已发布作业可关闭；关闭后学生不可再提交，教师仍可批改已提交作业")
    public ApiResponse<HomeworkDetailVo> close(@PathVariable Long id) {
        return ApiResponse.success(homeworkService.close(id));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除草稿作业", description = "仅草稿作业可逻辑删除并解除题目引用；已发布/已关闭作业不可删除")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        homeworkService.delete(id);
        return ApiResponse.success();
    }

    @GetMapping("/{id}/submissions")
    @Operation(summary = "分页查询作业提交列表（教师端）",
            description = "返回当前作业全部学生的提交状态、提交/批改时间与得分；支持状态与学生姓名/学号筛选")
    public ApiResponse<PageResponse<HomeworkSubmissionListVo>> pageSubmissions(
            @PathVariable Long id,
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10") long size,
            @Parameter(description = "提交状态：PENDING_SUBMIT/PENDING_GRADE/GRADED")
            @RequestParam(required = false) String status,
            @Parameter(description = "学生姓名 / 学号关键字") @RequestParam(required = false) String studentKeyword) {
        return ApiResponse.success(homeworkService.pageSubmissions(
                id, page, size, status, studentKeyword));
    }

    @GetMapping("/{id}/submissions/{submissionId}")
    @Operation(summary = "查询提交详情（教师端）",
            description = "返回学生逐题作答、绑定版本题目内容与参考答案，供教师人工批改")
    public ApiResponse<HomeworkSubmissionDetailVo> getSubmission(@PathVariable Long id,
                                                                 @PathVariable Long submissionId) {
        return ApiResponse.success(homeworkService.getSubmission(id, submissionId));
    }

    @PostMapping("/{id}/submissions/{submissionId}/grade")
    @Operation(summary = "人工批改作业",
            description = "仅待批改提交可批改；必须为作业全部题目给出不超过分值的得分，批改后总分自动汇总并锁定")
    public ApiResponse<HomeworkSubmissionDetailVo> grade(@PathVariable Long id,
                                                         @PathVariable Long submissionId,
                                                         @Valid @RequestBody HomeworkGradeRequest request) {
        return ApiResponse.success(homeworkService.grade(id, submissionId, request));
    }
}
