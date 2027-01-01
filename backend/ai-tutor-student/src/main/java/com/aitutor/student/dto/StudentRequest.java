package com.aitutor.student.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * 学生档案新增/更新请求体。
 */
@Schema(description = "学生档案保存请求")
public record StudentRequest(

        @Schema(description = "学号（租户内唯一）", example = "S20260002")
        @NotBlank(message = "学号不能为空")
        @Size(max = 32, message = "学号长度不能超过 32 个字符")
        String studentNo,

        @Schema(description = "学生姓名", example = "林小满")
        @NotBlank(message = "姓名不能为空")
        @Size(max = 64, message = "姓名长度不能超过 64 个字符")
        String name,

        @Schema(description = "昵称", example = "小满")
        @Size(max = 64, message = "昵称长度不能超过 64 个字符")
        String nickname,

        @Schema(description = "性别：0 未知，1 男，2 女；新增时为空默认 0", example = "2")
        @Min(value = 0, message = "性别取值只能为 0/1/2")
        @Max(value = 2, message = "性别取值只能为 0/1/2")
        Integer gender,

        @Schema(description = "出生日期", example = "2014-09-01")
        @Past(message = "出生日期必须早于今天")
        LocalDate birthDate,

        @Schema(description = "年级", example = "初一")
        @Size(max = 32, message = "年级长度不能超过 32 个字符")
        String grade,

        @Schema(description = "就读学校", example = "示范实验中学")
        @Size(max = 128, message = "学校名称长度不能超过 128 个字符")
        String school,

        @Schema(description = "头像地址")
        @Size(max = 512, message = "头像地址长度不能超过 512 个字符")
        String avatarUrl,

        @Schema(description = "监护人姓名", example = "林妈妈")
        @Size(max = 64, message = "监护人姓名长度不能超过 64 个字符")
        String guardianName,

        @Schema(description = "监护人电话", example = "13800000000")
        @Size(max = 32, message = "监护人电话长度不能超过 32 个字符")
        String guardianPhone,

        @Schema(description = "状态：1 在读，0 归档；新增时为空默认 1，更新时为空保持原值", example = "1")
        @Min(value = 0, message = "状态取值只能为 0/1")
        @Max(value = 1, message = "状态取值只能为 0/1")
        Integer status,

        @Schema(description = "备注")
        @Size(max = 500, message = "备注长度不能超过 500 个字符")
        String remark,

        @Schema(description = "关联登录账号用户 ID（可选；仅可绑定当前租户的 STUDENT 角色账号，用于学生端识别本人档案）",
                example = "5")
        Long userId
) {
}
