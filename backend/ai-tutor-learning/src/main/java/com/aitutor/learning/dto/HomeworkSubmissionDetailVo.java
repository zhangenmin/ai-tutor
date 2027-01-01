package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 作业提交详情（教师端，含学生作答与参考答案，供人工批改）。
 */
@Schema(description = "作业提交详情（教师端）")
public record HomeworkSubmissionDetailVo(

        @Schema(description = "提交记录 ID")
        Long id,

        @Schema(description = "作业 ID")
        Long homeworkId,

        @Schema(description = "作业编码")
        String homeworkCode,

        @Schema(description = "作业标题")
        String homeworkTitle,

        @Schema(description = "所属科目 ID")
        Long subjectId,

        @Schema(description = "所属科目名称")
        String subjectName,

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

        @Schema(description = "作业满分")
        Integer homeworkTotalScore,

        @Schema(description = "教师总评")
        String teacherComment,

        @Schema(description = "学生 ID")
        Long studentId,

        @Schema(description = "学号")
        String studentNo,

        @Schema(description = "学生姓名")
        String studentName,

        @Schema(description = "逐题作答与评分（按作业题目顺序）")
        List<HomeworkSubmissionAnswerVo> answers,

        @Schema(description = "创建时间（UTC）")
        OffsetDateTime createdAt,

        @Schema(description = "更新时间（UTC）")
        OffsetDateTime updatedAt
) {
}
