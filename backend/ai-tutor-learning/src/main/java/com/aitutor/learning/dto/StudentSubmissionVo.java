package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 学生对某次作业的提交信息视图。
 */
@Schema(description = "我的作业提交（学生端）")
public record StudentSubmissionVo(

        @Schema(description = "提交记录 ID")
        Long id,

        @Schema(description = "提交状态：PENDING_SUBMIT/PENDING_GRADE/GRADED")
        String status,

        @Schema(description = "提交时间（UTC）")
        OffsetDateTime submittedAt,

        @Schema(description = "批改时间（UTC）")
        OffsetDateTime gradedAt,

        @Schema(description = "我的得分；仅已批改后返回")
        Integer myScore,

        @Schema(description = "教师总评；仅已批改后返回")
        String teacherComment,

        @Schema(description = "逐题作答与评分；未提交时为空数组")
        List<StudentSubmissionAnswerVo> answers
) {
}
