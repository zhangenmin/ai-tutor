package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/**
 * 作业列表项（教师端）。
 */
@Schema(description = "作业列表项（教师端）")
public record HomeworkListVo(

        @Schema(description = "作业 ID")
        Long id,

        @Schema(description = "所属租户 ID")
        Long tenantId,

        @Schema(description = "所属科目 ID")
        Long subjectId,

        @Schema(description = "所属科目名称")
        String subjectName,

        @Schema(description = "作业编码")
        String homeworkCode,

        @Schema(description = "作业标题")
        String title,

        @Schema(description = "作业状态：DRAFT/PUBLISHED/CLOSED")
        String status,

        @Schema(description = "截止时间（UTC）")
        OffsetDateTime dueAt,

        @Schema(description = "作业总分")
        Integer totalScore,

        @Schema(description = "题目数量")
        Integer questionCount,

        @Schema(description = "已生成提交记录总数")
        Integer submissionCount,

        @Schema(description = "已提交人数（待批改 + 已批改）")
        Integer submittedCount,

        @Schema(description = "已批改人数")
        Integer gradedCount,

        @Schema(description = "发布时间（UTC）")
        OffsetDateTime publishedAt,

        @Schema(description = "创建时间（UTC）")
        OffsetDateTime createdAt,

        @Schema(description = "更新时间（UTC）")
        OffsetDateTime updatedAt
) {
}
