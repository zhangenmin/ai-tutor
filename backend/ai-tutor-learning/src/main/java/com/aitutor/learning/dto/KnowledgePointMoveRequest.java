package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;

/**
 * 知识点移动请求体。
 */
@Schema(description = "知识点移动请求：将知识点移动到指定父节点下，或移动到根级")
public record KnowledgePointMoveRequest(

        @Schema(description = "目标父知识点 ID；为 null 表示移动到根级", example = "10", nullable = true)
        Long parentId,

        @Schema(description = "新的同级排序值；为空时自动排到目标父节点下的最后", example = "10", nullable = true)
        @Min(value = 0, message = "排序值不能小于 0")
        Integer sortOrder
) {
}
