package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 学生端作业详情（脱敏，仅包含本人提交信息）。
 */
@Schema(description = "作业详情（学生端，已脱敏）")
public record StudentHomeworkDetailVo(

        @Schema(description = "作业 ID")
        Long id,

        @Schema(description = "作业编码")
        String homeworkCode,

        @Schema(description = "作业标题")
        String title,

        @Schema(description = "作业说明")
        String description,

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

        @Schema(description = "我的提交信息")
        StudentSubmissionVo submission,

        @Schema(description = "作业题目列表（已脱敏，不含答案/解析/正确性标记）")
        List<StudentHomeworkQuestionVo> questions
) {
}
