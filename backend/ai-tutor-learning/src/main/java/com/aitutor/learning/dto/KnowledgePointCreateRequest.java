package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 知识点新增请求体。
 */
@Schema(description = "知识点新增请求")
public record KnowledgePointCreateRequest(

        @Schema(description = "所属科目 ID（必须属于当前租户）", example = "1")
        @NotNull(message = "所属科目不能为空")
        Long subjectId,

        @Schema(description = "父知识点 ID；为空表示根节点", example = "10")
        Long parentId,

        @Schema(description = "知识点编码（租户内唯一）", example = "MATH-7-01")
        @NotBlank(message = "知识点编码不能为空")
        @Size(max = 64, message = "知识点编码长度不能超过 64 个字符")
        @Pattern(regexp = "^[A-Za-z0-9_.-]+$", message = "知识点编码只能包含字母、数字、下划线、短横线和点")
        String pointCode,

        @Schema(description = "知识点名称", example = "有理数")
        @NotBlank(message = "知识点名称不能为空")
        @Size(max = 128, message = "知识点名称长度不能超过 128 个字符")
        String pointName,

        @Schema(description = "知识点描述")
        @Size(max = 1000, message = "知识点描述长度不能超过 1000 个字符")
        String description,

        @Schema(description = "适用最低年级（1-12）", example = "7")
        @NotNull(message = "最低年级不能为空")
        @Min(value = 1, message = "最低年级取值只能为 1-12")
        @Max(value = 12, message = "最低年级取值只能为 1-12")
        Integer gradeMin,

        @Schema(description = "适用最高年级（1-12）", example = "7")
        @NotNull(message = "最高年级不能为空")
        @Min(value = 1, message = "最高年级取值只能为 1-12")
        @Max(value = 12, message = "最高年级取值只能为 1-12")
        Integer gradeMax,

        @Schema(description = "难度：1-5，1 最容易；为空默认 2", example = "2")
        @Min(value = 1, message = "难度取值只能为 1-5")
        @Max(value = 5, message = "难度取值只能为 1-5")
        Integer difficulty,

        @Schema(description = "同级排序值；为空时自动排在最后", example = "10")
        @Min(value = 0, message = "排序值不能小于 0")
        Integer sortOrder,

        @Schema(description = "状态：1 启用，0 停用；为空默认 1", example = "1")
        @Min(value = 0, message = "状态取值只能为 0/1")
        @Max(value = 1, message = "状态取值只能为 0/1")
        Integer status
) {
}
