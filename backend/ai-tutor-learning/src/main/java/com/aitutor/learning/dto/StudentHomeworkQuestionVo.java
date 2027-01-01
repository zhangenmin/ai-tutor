package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 学生端作业题目视图：仅包含作答所需内容，绝不包含参考答案、解析、评分标准或正确性标记。
 */
@Schema(description = "作业题目（学生端，已脱敏）")
public record StudentHomeworkQuestionVo(

        @Schema(description = "题目 ID")
        Long questionId,

        @Schema(description = "题目编码")
        String questionCode,

        @Schema(description = "题型")
        String questionType,

        @Schema(description = "题干")
        String stem,

        @Schema(description = "难度：1-5")
        Integer difficulty,

        @Schema(description = "适用最低年级")
        Integer gradeMin,

        @Schema(description = "适用最高年级")
        Integer gradeMax,

        @Schema(description = "关联知识点")
        List<QuestionKnowledgePointVo> knowledgePoints,

        @Schema(description = "选项列表，不包含正确性标记")
        List<QuestionOptionVo> options,

        @Schema(description = "本题分值")
        Integer score,

        @Schema(description = "展示顺序")
        Integer sortOrder
) {
}
