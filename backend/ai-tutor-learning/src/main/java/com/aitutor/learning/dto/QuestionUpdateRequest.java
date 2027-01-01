package com.aitutor.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 更新题目内容请求体。
 * <p>所属科目、题目编码与题型创建后不可修改：最新版本为草稿时原地更新，
 * 最新版本已发布时自动创建新的草稿版本。
 */
@Schema(description = "更新题目内容请求")
public record QuestionUpdateRequest(

        @Schema(description = "题干", example = "下列各数中，属于有理数的是（ ）")
        @NotBlank(message = "题干不能为空")
        @Size(max = 20000, message = "题干长度不能超过 20000 个字符")
        String stem,

        @Schema(description = "难度：1-5", example = "2")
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
