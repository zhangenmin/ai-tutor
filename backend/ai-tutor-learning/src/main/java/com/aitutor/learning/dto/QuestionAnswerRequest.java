package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/**
 * 答案与解析请求体。
 */
@Schema(description = "答案与解析")
public record QuestionAnswerRequest(

        @Schema(description = "结构化答案，按题型约定字段",
                example = "{\"correctOptionKeys\":[\"A\"]}")
        Map<String, Object> answerData,

        @Schema(description = "参考答案（解答题必填；客观题留空时由服务端生成）")
        String referenceAnswer,

        @Schema(description = "解析")
        String explanation,

        @Schema(description = "主观题评分标准/要点")
        String scoringRubric
) {
}
