package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/**
 * 学生端作业列表项。
 */
@Schema(description = "作业列表项（学生端）")
public record StudentHomeworkListVo(

        @Schema(description = "作业 ID")
        Long id,

        @Schema(description = "作业编码")
        String homeworkCode,

        @Schema(description = "作业标题")
        String title,

        @Schema(description = "所属科目 ID")
        Long subjectId,

        @Schema(description = "所属科目名称")
        String subjectName,

        @Schema(description = "作业状态：PUBLISHED/CLOSED")
        String status,

        @Schema(description = "截止时间（UTC）")
        OffsetDateTime dueAt,

        @Schema(description = "作业满分")
        Integer totalScore,

        @Schema(description = "题目数量")
        Integer questionCount,

        @Schema(description = "发布时间（UTC）")
        OffsetDateTime publishedAt,

        @Schema(description = "我的提交记录 ID")
        Long submissionId,

        @Schema(description = "我的提交状态：PENDING_SUBMIT/PENDING_GRADE/GRADED")
        String submissionStatus,

        @Schema(description = "我的提交时间（UTC）")
        OffsetDateTime submittedAt,

        @Schema(description = "批改时间（UTC）")
        OffsetDateTime gradedAt,

        @Schema(description = "我的得分；仅已批改后返回")
        Integer myScore,

        @Schema(description = "教师总评；仅已批改后返回")
        String teacherComment,

        @Schema(description = "当前是否可提交：作业已发布、本人待提交且未过截止时间")
        Boolean canSubmit
) {
}
