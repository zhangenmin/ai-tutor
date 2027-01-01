package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 作业题目关联请求项。
 */
@Schema(description = "作业题目及分值")
public record HomeworkQuestionRequest(

        @Schema(description = "题目 ID（必须属于当前租户、同一科目且处于已发布状态）", example = "1")
        @NotNull(message = "题目 ID 不能为空")
        Long questionId,

        @Schema(description = "本题分值：1-100", example = "10")
        @NotNull(message = "题目分值不能为空")
        @Min(value = 1, message = "题目分值只能为 1-100")
        @Max(value = 100, message = "题目分值只能为 1-100")
        Integer score
) {
}
