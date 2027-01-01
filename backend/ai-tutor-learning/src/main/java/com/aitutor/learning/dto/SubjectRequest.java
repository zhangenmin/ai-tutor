package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 科目新增/更新请求体。
 */
@Schema(description = "科目保存请求")
public record SubjectRequest(

        @Schema(description = "科目编码（租户内唯一）", example = "MATH")
        @NotBlank(message = "科目编码不能为空")
        @Size(max = 64, message = "科目编码长度不能超过 64 个字符")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "科目编码只能包含字母、数字、下划线和短横线")
        String subjectCode,

        @Schema(description = "科目名称", example = "数学")
        @NotBlank(message = "科目名称不能为空")
        @Size(max = 128, message = "科目名称长度不能超过 128 个字符")
        String subjectName,

        @Schema(description = "学段：PRIMARY 小学 / JUNIOR 初中 / SENIOR 高中", example = "JUNIOR")
        @NotBlank(message = "学段不能为空")
        @Pattern(regexp = "^(PRIMARY|JUNIOR|SENIOR)$", message = "学段取值只能为 PRIMARY/JUNIOR/SENIOR")
        String educationStage,

        @Schema(description = "适用最低年级（1-12）", example = "7")
        @NotNull(message = "最低年级不能为空")
        @Min(value = 1, message = "最低年级取值只能为 1-12")
        @Max(value = 12, message = "最低年级取值只能为 1-12")
        Integer gradeMin,

        @Schema(description = "适用最高年级（1-12）", example = "9")
        @NotNull(message = "最高年级不能为空")
        @Min(value = 1, message = "最高年级取值只能为 1-12")
        @Max(value = 12, message = "最高年级取值只能为 1-12")
        Integer gradeMax,

        @Schema(description = "科目描述")
        @Size(max = 500, message = "科目描述长度不能超过 500 个字符")
        String description,

        @Schema(description = "状态：1 启用，0 停用；新增时为空默认 1，更新时为空保持原值", example = "1")
        @Min(value = 0, message = "状态取值只能为 0/1")
        @Max(value = 1, message = "状态取值只能为 0/1")
        Integer status
) {
}
