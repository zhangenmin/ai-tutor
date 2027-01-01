package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/**
 * 作业提交列表项（教师端）。
 */
@Schema(description = "作业提交列表项（教师端）")
public record HomeworkSubmissionListVo(

        @Schema(description = "提交记录 ID")
        Long id,

        @Schema(description = "作业 ID")
        Long homeworkId,

        @Schema(description = "学生 ID")
        Long studentId,

        @Schema(description = "学号")
        String studentNo,

        @Schema(description = "学生姓名")
        String studentName,

        @Schema(description = "提交状态：PENDING_SUBMIT/PENDING_GRADE/GRADED")
        String status,

        @Schema(description = "提交时间（UTC）")
        OffsetDateTime submittedAt,

        @Schema(description = "批改时间（UTC）")
        OffsetDateTime gradedAt,

        @Schema(description = "批改教师用户 ID")
        Long gradedBy,

        @Schema(description = "批改后的作业总分；未批改为空")
        Integer totalScore,

        @Schema(description = "创建时间（UTC）")
        OffsetDateTime createdAt,

        @Schema(description = "更新时间（UTC）")
        OffsetDateTime updatedAt
) {
}
