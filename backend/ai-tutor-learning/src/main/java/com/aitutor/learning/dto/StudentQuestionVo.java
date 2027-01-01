package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 学生端题目视图对象。
 * <p>仅包含已发布题目当前生效版本，不包含答案、解析、评分标准或正确性标记。
 */
@Schema(description = "题目（学生端，已脱敏）")
public record StudentQuestionVo(

        @Schema(description = "题目 ID")
        Long id,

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

        @Schema(description = "所属科目 ID")
        Long subjectId,

        @Schema(description = "所属科目名称")
        String subjectName,

        @Schema(description = "关联知识点")
        List<QuestionKnowledgePointVo> knowledgePoints,

        @Schema(description = "选项列表，非选择题为空数组")
        List<QuestionOptionVo> options,

        @Schema(description = "当前生效版本号")
        Integer versionNo
) {
}
