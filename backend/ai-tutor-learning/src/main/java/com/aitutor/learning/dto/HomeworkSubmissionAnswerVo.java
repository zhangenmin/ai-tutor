package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 提交详情中的逐题作答与评分（教师端）。
 */
@Schema(description = "逐题作答与评分（教师端）")
public record HomeworkSubmissionAnswerVo(

        @Schema(description = "作答记录 ID；尚未作答时为空")
        Long id,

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

        @Schema(description = "选项列表")
        List<QuestionOptionVo> options,

        @Schema(description = "参考答案与解析（仅教师端）")
        QuestionAnswerVo answer,

        @Schema(description = "本题满分")
        Integer maxScore,

        @Schema(description = "展示顺序")
        Integer sortOrder,

        @Schema(description = "学生作答内容；未作答为空字符串，待提交时为空")
        String answerContent,

        @Schema(description = "教师给出的本题得分；未批改为空")
        Integer score,

        @Schema(description = "教师本题批注")
        String comment
) {
}
