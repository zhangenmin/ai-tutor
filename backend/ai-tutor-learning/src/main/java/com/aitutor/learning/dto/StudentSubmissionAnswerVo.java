package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 学生本人作答与教师评分视图。
 */
@Schema(description = "学生本人作答与评分")
public record StudentSubmissionAnswerVo(

        @Schema(description = "题目 ID")
        Long questionId,

        @Schema(description = "作答内容")
        String answerContent,

        @Schema(description = "教师给出的得分；仅已批改后返回")
        Integer score,

        @Schema(description = "教师本题批注；仅已批改后返回")
        String comment
) {
}
