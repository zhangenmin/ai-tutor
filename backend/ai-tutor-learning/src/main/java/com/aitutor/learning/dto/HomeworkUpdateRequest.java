package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 更新草稿作业请求体。所属科目与作业编码创建后不可修改。
 */
@Schema(description = "更新草稿作业请求")
public record HomeworkUpdateRequest(

        @Schema(description = "作业标题", example = "有理数巩固练习")
        @NotBlank(message = "作业标题不能为空")
        @Size(max = 200, message = "作业标题长度不能超过 200 个字符")
        String title,

        @Schema(description = "作业说明；传空会清空说明")
        @Size(max = 5000, message = "作业说明长度不能超过 5000 个字符")
        String description,

        @Schema(description = "截止时间（ISO-8601 带时区）；传空会清空截止时间")
        OffsetDateTime dueAt,

        @Schema(description = "作业题目及分值列表，至少一道题，按数组顺序展示")
        @NotEmpty(message = "作业题目不能为空")
        @Size(max = 100, message = "作业题目数量不能超过 100 道")
        List<@Valid @NotNull(message = "题目不能为空") HomeworkQuestionRequest> questions
) {
}
