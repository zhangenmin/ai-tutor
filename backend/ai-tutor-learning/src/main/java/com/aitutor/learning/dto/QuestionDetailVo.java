package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 教师端题目完整详情，包含答案、解析、评分标准与知识点。
 */
@Schema(description = "题目详情（教师端）")
public record QuestionDetailVo(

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

        @Schema(description = "版本 ID")
        Long versionId,

        @Schema(description = "版本号")
        Integer versionNo,

        @Schema(description = "版本状态：DRAFT/PUBLISHED/ARCHIVED")
        String versionStatus,

        @Schema(description = "题干")
        String stem,

        @Schema(description = "难度：1-5")
        Integer difficulty,

        @Schema(description = "适用最低年级")
        Integer gradeMin,

        @Schema(description = "适用最高年级")
        Integer gradeMax,

        @Schema(description = "关联知识点 ID 列表")
        List<Long> knowledgePointIds,

        @Schema(description = "关联知识点列表")
        List<QuestionKnowledgePointVo> knowledgePoints,

        @Schema(description = "选项列表")
        List<QuestionOptionVo> options,

        @Schema(description = "答案与解析（仅教师端）")
        QuestionAnswerVo answer,

        @Schema(description = "当前已发布版本号；未发布时为空")
        Integer publishedVersionNo,

        @Schema(description = "最新版本号")
        Integer latestVersionNo,

        @Schema(description = "是否存在草稿版本")
        Boolean hasDraft,

        @Schema(description = "当前版本发布时间（UTC）")
        OffsetDateTime publishedAt,

        @Schema(description = "创建时间（UTC）")
        OffsetDateTime createdAt,

        @Schema(description = "更新时间（UTC）")
        OffsetDateTime updatedAt
) {
}
