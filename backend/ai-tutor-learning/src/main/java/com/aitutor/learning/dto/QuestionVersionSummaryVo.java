package com.aitutor.learning.dto;

import com.aitutor.learning.entity.QuestionVersion;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/**
 * 题目版本历史摘要。
 */
@Schema(description = "题目版本摘要")
public record QuestionVersionSummaryVo(

        @Schema(description = "版本 ID")
        Long id,

        @Schema(description = "题目内版本号")
        Integer versionNo,

        @Schema(description = "版本状态：DRAFT/PUBLISHED/ARCHIVED")
        String status,

        @Schema(description = "题干")
        String stem,

        @Schema(description = "难度：1-5")
        Integer difficulty,

        @Schema(description = "适用最低年级")
        Integer gradeMin,

        @Schema(description = "适用最高年级")
        Integer gradeMax,

        @Schema(description = "发布时间（UTC）")
        OffsetDateTime publishedAt,

        @Schema(description = "发布人用户 ID")
        Long publishedBy,

        @Schema(description = "创建时间（UTC）")
        OffsetDateTime createdAt,

        @Schema(description = "更新时间（UTC）")
        OffsetDateTime updatedAt
) {

    public static QuestionVersionSummaryVo from(QuestionVersion version) {
        return new QuestionVersionSummaryVo(
                version.getId(),
                version.getVersionNo(),
                version.getStatus(),
                version.getStem(),
                version.getDifficulty(),
                version.getGradeMin(),
                version.getGradeMax(),
                version.getPublishedAt(),
                version.getPublishedBy(),
                version.getCreatedAt(),
                version.getUpdatedAt());
    }
}
