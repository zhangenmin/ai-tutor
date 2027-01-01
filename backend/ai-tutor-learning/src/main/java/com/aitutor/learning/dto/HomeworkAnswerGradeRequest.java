package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 教师人工批改的逐题评分项。
 */
@Schema(description = "逐题评分")
public record HomeworkAnswerGradeRequest(

        @Schema(description = "题目 ID", example = "1")
        @NotNull(message = "题目 ID 不能为空")
        Long questionId,

        @Schema(description = "本题得分，不能超过作业中该题分值", example = "8")
        @NotNull(message = "题目得分不能为空")
        @Min(value = 0, message = "题目得分不能小于 0")
        @Max(value = 100, message = "题目得分不能超过 100")
        Integer score,

        @Schema(description = "本题批注")
        @Size(max = 1000, message = "题目批注长度不能超过 1000 个字符")
        String comment
) {
}
