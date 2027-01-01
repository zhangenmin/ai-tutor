package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 学生提交作业的逐题作答项。
 */
@Schema(description = "学生作答项")
public record HomeworkAnswerSubmitRequest(

        @Schema(description = "题目 ID", example = "1")
        @NotNull(message = "题目 ID 不能为空")
        Long questionId,

        @Schema(description = "作答内容：选择题为选项 key（多选用逗号分隔）、判断题为 true/false、"
                + "填空/解答题为文本；允许留空表示未作答", example = "C")
        @Size(max = 20000, message = "作答内容长度不能超过 20000 个字符")
        String answerContent
) {
}
