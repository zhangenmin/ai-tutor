package com.aitutor.learning.dto;

import com.aitutor.learning.entity.Subject;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/**
 * 科目对外视图对象。
 */
@Schema(description = "科目")
public record SubjectVo(

        @Schema(description = "科目 ID", example = "1")
        Long id,

        @Schema(description = "所属租户 ID", example = "1")
        Long tenantId,

        @Schema(description = "科目编码", example = "MATH")
        String subjectCode,

        @Schema(description = "科目名称", example = "数学")
        String subjectName,

        @Schema(description = "学段：PRIMARY 小学 / JUNIOR 初中 / SENIOR 高中", example = "JUNIOR")
        String educationStage,

        @Schema(description = "适用最低年级", example = "7")
        Integer gradeMin,

        @Schema(description = "适用最高年级", example = "9")
        Integer gradeMax,

        @Schema(description = "科目描述")
        String description,

        @Schema(description = "状态：1 启用，0 停用", example = "1")
        Integer status,

        @Schema(description = "创建时间（UTC）")
        OffsetDateTime createdAt,

        @Schema(description = "更新时间（UTC）")
        OffsetDateTime updatedAt
) {

    public static SubjectVo from(Subject subject) {
        return new SubjectVo(
                subject.getId(),
                subject.getTenantId(),
                subject.getSubjectCode(),
                subject.getSubjectName(),
                subject.getEducationStage(),
                subject.getGradeMin(),
                subject.getGradeMax(),
                subject.getDescription(),
                subject.getStatus(),
                subject.getCreatedAt(),
                subject.getUpdatedAt());
    }
}
