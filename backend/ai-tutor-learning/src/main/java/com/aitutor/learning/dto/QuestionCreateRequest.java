package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 新增题目请求体：创建题目的 v1 草稿版本。
 */
@Schema(description = "新增题目请求")
public record QuestionCreateRequest(

        @Schema(description = "所属科目 ID（必须属于当前租户）", example = "1")
        @NotNull(message = "所属科目不能为空")
        Long subjectId,

        @Schema(description = "题目编码（租户内唯一，创建后不可修改）", example = "MATH-7-0001")
        @NotBlank(message = "题目编码不能为空")
        @Size(max = 64, message = "题目编码长度不能超过 64 个字符")
        @Pattern(regexp = "^[A-Za-z0-9_.-]+$", message = "题目编码只能包含字母、数字、下划线、短横线和点")
        String questionCode,

        @Schema(description = "题型：SINGLE_CHOICE / MULTIPLE_CHOICE / TRUE_FALSE / FILL_BLANK / SHORT_ANSWER",
                example = "SINGLE_CHOICE")
        @NotBlank(message = "题型不能为空")
        @Pattern(regexp = "^(SINGLE_CHOICE|MULTIPLE_CHOICE|TRUE_FALSE|FILL_BLANK|SHORT_ANSWER)$",
                message = "题型不支持的取值")
        String questionType,

        @Schema(description = "题干", example = "下列各数中，属于有理数的是（ ）")
        @NotBlank(message = "题干不能为空")
        @Size(max = 20000, message = "题干长度不能超过 20000 个字符")
        String stem,

        @Schema(description = "难度：1-5，1 最容易；为空默认 2", example = "2")
        @Min(value = 1, message = "难度取值只能为 1-5")
        @Max(value = 5, message = "难度取值只能为 1-5")
        Integer difficulty,

        @Schema(description = "适用最低年级（1-12）", example = "7")
        @NotNull(message = "最低年级不能为空")
        @Min(value = 1, message = "最低年级取值只能为 1-12")
        @Max(value = 12, message = "最低年级取值只能为 1-12")
        Integer gradeMin,

        @Schema(description = "适用最高年级（1-12）", example = "7")
        @NotNull(message = "最高年级不能为空")
        @Min(value = 1, message = "最高年级取值只能为 1-12")
        @Max(value = 12, message = "最高年级取值只能为 1-12")
        Integer gradeMax,

        @Schema(description = "关联知识点 ID 列表，至少一个，且必须属于题目所属科目")
        @NotEmpty(message = "知识点不能为空")
        List<@NotNull(message = "知识点 ID 不能为空") Long> knowledgePointIds,

        @Schema(description = "选择题选项；仅单选/多选需要，其他题型不得传选项")
        List<@NotNull(message = "选项不能为空") QuestionOptionRequest> options,

        @Schema(description = "答案与解析")
        @NotNull(message = "答案不能为空")
        @Valid
        QuestionAnswerRequest answer
) {
}
