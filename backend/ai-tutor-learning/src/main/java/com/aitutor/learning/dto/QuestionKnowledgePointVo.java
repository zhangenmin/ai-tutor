package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 题目关联的精简知识点视图。
 */
@Schema(description = "题目关联知识点")
public record QuestionKnowledgePointVo(

        @Schema(description = "知识点 ID", example = "10")
        Long id,

        @Schema(description = "知识点编码", example = "MATH-7-01")
        String pointCode,

        @Schema(description = "知识点名称", example = "有理数")
        String pointName
) {
}
