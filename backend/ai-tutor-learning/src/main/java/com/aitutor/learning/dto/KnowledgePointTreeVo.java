package com.aitutor.learning.dto;

import com.aitutor.learning.entity.KnowledgePoint;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 知识点树节点视图对象。
 */
@Schema(description = "知识点树节点")
public record KnowledgePointTreeVo(

        @Schema(description = "知识点 ID", example = "1")
        Long id,

        @Schema(description = "所属租户 ID", example = "1")
        Long tenantId,

        @Schema(description = "所属科目 ID", example = "1")
        Long subjectId,

        @Schema(description = "父知识点 ID；为空表示根节点", example = "10")
        Long parentId,

        @Schema(description = "知识点编码", example = "MATH-7-01")
        String pointCode,

        @Schema(description = "知识点名称", example = "有理数")
        String pointName,

        @Schema(description = "知识点描述")
        String description,

        @Schema(description = "适用最低年级", example = "7")
        Integer gradeMin,

        @Schema(description = "适用最高年级", example = "7")
        Integer gradeMax,

        @Schema(description = "难度：1-5", example = "2")
        Integer difficulty,

        @Schema(description = "同级排序值", example = "10")
        Integer sortOrder,

        @Schema(description = "状态：1 启用，0 停用", example = "1")
        Integer status,

        @Schema(description = "创建时间（UTC）")
        OffsetDateTime createdAt,

        @Schema(description = "更新时间（UTC）")
        OffsetDateTime updatedAt,

        @Schema(description = "子知识点列表")
        List<KnowledgePointTreeVo> children
) {

    public static KnowledgePointTreeVo from(KnowledgePoint point, List<KnowledgePointTreeVo> children) {
        return new KnowledgePointTreeVo(
                point.getId(),
                point.getTenantId(),
                point.getSubjectId(),
                point.getParentId(),
                point.getPointCode(),
                point.getPointName(),
                point.getDescription(),
                point.getGradeMin(),
                point.getGradeMax(),
                point.getDifficulty(),
                point.getSortOrder(),
                point.getStatus(),
                point.getCreatedAt(),
                point.getUpdatedAt(),
                children == null ? List.of() : children);
    }
}
