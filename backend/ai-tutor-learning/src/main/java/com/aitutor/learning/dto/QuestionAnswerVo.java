package com.aitutor.learning.dto;

import com.aitutor.learning.entity.QuestionAnswer;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/**
 * 教师端答案与解析视图对象，仅在教师/管理员接口返回。
 */
@Schema(description = "答案与解析（仅教师端）")
public record QuestionAnswerVo(

        @Schema(description = "结构化答案")
        Map<String, Object> answerData,

        @Schema(description = "参考答案")
        String referenceAnswer,

        @Schema(description = "解析")
        String explanation,

        @Schema(description = "评分标准/要点")
        String scoringRubric
) {

    public static QuestionAnswerVo from(QuestionAnswer answer) {
        if (answer == null) {
            return null;
        }
        return new QuestionAnswerVo(
                answer.getAnswerData(),
                answer.getReferenceAnswer(),
                answer.getExplanation(),
                answer.getScoringRubric());
    }
}
