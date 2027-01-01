package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 新增作业（草稿）请求体。
 */
@Schema(description = "新增作业请求")
public record HomeworkCreateRequest(

        @Schema(description = "所属科目 ID（必须属于当前租户）", example = "1")
        @NotNull(message = "所属科目不能为空")
        Long subjectId,

        @Schema(description = "作业编码（租户内唯一，创建后不可修改）", example = "HW-MATH-0001")
        @NotBlank(message = "作业编码不能为空")
        @Size(max = 64, message = "作业编码长度不能超过 64 个字符")
        @Pattern(regexp = "^[A-Za-z0-9_.-]+$", message = "作业编码只能包含字母、数字、下划线、短横线和点")
        String homeworkCode,

        @Schema(description = "作业标题", example = "有理数巩固练习")
        @NotBlank(message = "作业标题不能为空")
        @Size(max = 200, message = "作业标题长度不能超过 200 个字符")
        String title,

        @Schema(description = "作业说明", example = "完成课本第 12 页练习 1-5 题")
        @Size(max = 5000, message = "作业说明长度不能超过 5000 个字符")
        String description,

        @Schema(description = "截止时间（ISO-8601 带时区，如 2026-12-31T15:00:00+08:00）；为空表示不设截止时间")
        OffsetDateTime dueAt,

        @Schema(description = "作业题目及分值列表，至少一道题，按数组顺序展示")
        @NotEmpty(message = "作业题目不能为空")
        @Size(max = 100, message = "作业题目数量不能超过 100 道")
        List<@Valid @NotNull(message = "题目不能为空") HomeworkQuestionRequest> questions
) {
}
