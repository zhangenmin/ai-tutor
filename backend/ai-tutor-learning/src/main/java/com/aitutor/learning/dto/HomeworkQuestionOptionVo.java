package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 教师布置作业时可选的已发布题目摘要（当前发布版本）。
 */
@Schema(description = "可选已发布题目")
public record HomeworkQuestionOptionVo(

        @Schema(description = "题目 ID")
        Long id,

        @Schema(description = "题目编码")
        String questionCode,

        @Schema(description = "题型")
        String questionType,

        @Schema(description = "当前发布版本题干")
        String stem,

        @Schema(description = "难度：1-5")
        Integer difficulty,

        @Schema(description = "适用最低年级")
        Integer gradeMin,

        @Schema(description = "适用最高年级")
        Integer gradeMax,

        @Schema(description = "当前发布版本号")
        Integer versionNo
) {
}
