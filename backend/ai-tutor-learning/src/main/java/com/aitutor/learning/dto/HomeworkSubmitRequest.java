package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 学生提交作业请求体：一次性提交，未包含的题目按未作答保存。
 */
@Schema(description = "学生提交作业请求")
public record HomeworkSubmitRequest(

        @Schema(description = "逐题作答列表；同一题目只能出现一次，未包含的题目按未作答处理")
        @NotNull(message = "作答列表不能为空")
        @Size(max = 100, message = "作答数量不能超过 100 道")
        List<@Valid @NotNull(message = "作答项不能为空") HomeworkAnswerSubmitRequest> answers
) {
}
