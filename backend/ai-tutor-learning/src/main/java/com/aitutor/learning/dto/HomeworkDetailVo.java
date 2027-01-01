package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 作业详情（教师端）。
 */
@Schema(description = "作业详情（教师端）")
public record HomeworkDetailVo(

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

        @Schema(description = "作业说明")
        String description,

        @Schema(description = "作业状态：DRAFT/PUBLISHED/CLOSED")
        String status,

        @Schema(description = "截止时间（UTC）")
        OffsetDateTime dueAt,

        @Schema(description = "作业总分")
        Integer totalScore,

        @Schema(description = "题目数量")
        Integer questionCount,

        @Schema(description = "发布时间（UTC）")
        OffsetDateTime publishedAt,

        @Schema(description = "发布人用户 ID")
        Long publishedBy,

        @Schema(description = "已生成提交记录总数（发布时覆盖的在读学生数）")
        Integer submissionCount,

        @Schema(description = "待提交人数")
        Integer pendingSubmitCount,

        @Schema(description = "待批改人数")
        Integer pendingGradeCount,

        @Schema(description = "已批改人数")
        Integer gradedCount,

        @Schema(description = "作业题目列表（含绑定版本内容与参考答案）")
        List<HomeworkQuestionVo> questions,

        @Schema(description = "创建时间（UTC）")
        OffsetDateTime createdAt,

        @Schema(description = "更新时间（UTC）")
        OffsetDateTime updatedAt
) {
}
