package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 教师人工批改请求体：必须为作业中每道题给出得分。
 */
@Schema(description = "教师人工批改请求")
public record HomeworkGradeRequest(

        @Schema(description = "教师总评")
        @Size(max = 2000, message = "教师总评长度不能超过 2000 个字符")
        String teacherComment,

        @Schema(description = "逐题评分列表，必须覆盖作业全部题目且每题仅一条")
        @NotEmpty(message = "逐题评分不能为空")
        List<@Valid @NotNull(message = "评分项不能为空") HomeworkAnswerGradeRequest> answers
) {
}
