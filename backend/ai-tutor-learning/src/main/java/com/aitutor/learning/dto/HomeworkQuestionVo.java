package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 作业题目视图（教师端），包含绑定版本内容与参考答案，供布置查看与人工批改参考。
 */
@Schema(description = "作业题目（教师端）")
public record HomeworkQuestionVo(

        @Schema(description = "题目 ID")
        Long questionId,

        @Schema(description = "绑定的题目版本 ID")
        Long questionVersionId,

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

        @Schema(description = "选项列表，非选择题为空数组")
        List<QuestionOptionVo> options,

        @Schema(description = "参考答案与解析（仅教师端）")
        QuestionAnswerVo answer,

        @Schema(description = "本题分值")
        Integer score,

        @Schema(description = "展示顺序，越小越靠前")
        Integer sortOrder
) {
}
