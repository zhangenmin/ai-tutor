package com.aitutor.learning.dto;

import com.aitutor.learning.entity.QuestionOption;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 选项视图对象，不包含正确性标记。
 */
@Schema(description = "题目选项")
public record QuestionOptionVo(

        @Schema(description = "选项 key", example = "A")
        String optionKey,

        @Schema(description = "选项内容", example = "√2")
        String optionContent,

        @Schema(description = "展示顺序", example = "10")
        Integer sortOrder
) {

    public static QuestionOptionVo from(QuestionOption option) {
        return new QuestionOptionVo(option.getOptionKey(), option.getOptionContent(), option.getSortOrder());
    }
}
