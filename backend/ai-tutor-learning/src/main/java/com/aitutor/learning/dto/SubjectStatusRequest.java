package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 科目启用/停用请求体。
 */
@Schema(description = "科目状态变更请求")
public record SubjectStatusRequest(

        @Schema(description = "状态：1 启用，0 停用", example = "0")
        @NotNull(message = "状态不能为空")
        @Min(value = 0, message = "状态取值只能为 0/1")
        @Max(value = 1, message = "状态取值只能为 0/1")
        Integer status
) {
}
