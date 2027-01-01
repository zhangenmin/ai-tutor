package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 知识点排序调整请求体。
 */
@Schema(description = "知识点排序调整请求")
public record KnowledgePointSortRequest(

        @Schema(description = "同级排序值，越小越靠前", example = "20")
        @NotNull(message = "排序值不能为空")
        @Min(value = 0, message = "排序值不能小于 0")
        Integer sortOrder
) {
}
