package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 教师端题目列表项，不返回答案与解析。
 */
@Schema(description = "题目列表项（教师端）")
public record QuestionListVo(

        @Schema(description = "题目 ID")
        Long id,

        @Schema(description = "所属租户 ID")
        Long tenantId,

        @Schema(description = "所属科目 ID")
        Long subjectId,

        @Schema(description = "所属科目名称")
        String subjectName,

        @Schema(description = "题目编码")
        String questionCode,

        @Schema(description = "题型")
        String questionType,

        @Schema(description = "题目状态：DRAFT/PUBLISHED/ARCHIVED")
        String status,

        @Schema(description = "最新版本号（不含已逻辑删除版本）")
        Integer latestVersionNo,

        @Schema(description = "最新版本状态")
        String latestVersionStatus,

        @Schema(description = "当前已发布版本号；未发布时为空")
        Integer publishedVersionNo,

        @Schema(description = "是否存在草稿版本")
        Boolean hasDraft,

        @Schema(description = "最新版本题干")
        String stem,

        @Schema(description = "最新版本难度")
        Integer difficulty,

        @Schema(description = "最新版本适用最低年级")
        Integer gradeMin,

        @Schema(description = "最新版本适用最高年级")
        Integer gradeMax,

        @Schema(description = "最新版本关联知识点")
        List<QuestionKnowledgePointVo> knowledgePoints,

        @Schema(description = "创建时间（UTC）")
        OffsetDateTime createdAt,

        @Schema(description = "更新时间（UTC）")
        OffsetDateTime updatedAt
) {
}
