package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 选择题选项请求体。
 */
@Schema(description = "选择题选项")
public record QuestionOptionRequest(

        @Schema(description = "选项 key，单个大写字母 A-H", example = "A")
        String optionKey,

        @Schema(description = "选项内容", example = "√2")
        String optionContent,

        @Schema(description = "展示顺序，越小越靠前；为空默认 0", example = "10")
        Integer sortOrder
) {
}
