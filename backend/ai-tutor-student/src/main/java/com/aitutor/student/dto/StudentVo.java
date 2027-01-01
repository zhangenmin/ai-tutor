package com.aitutor.student.dto;

import com.aitutor.student.entity.Student;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 学生档案对外视图对象。
 */
@Schema(description = "学生档案")
public record StudentVo(

        @Schema(description = "学生 ID", example = "1")
        Long id,

        @Schema(description = "所属租户 ID", example = "1")
        Long tenantId,

        @Schema(description = "关联登录账号用户 ID；未绑定时为空", example = "5")
        Long userId,

        @Schema(description = "学号", example = "S20260001")
        String studentNo,

        @Schema(description = "姓名", example = "林小满")
        String name,

        @Schema(description = "昵称", example = "小满")
        String nickname,

        @Schema(description = "性别：0 未知，1 男，2 女", example = "2")
        Integer gender,

        @Schema(description = "出生日期", example = "2014-09-01")
        LocalDate birthDate,

        @Schema(description = "年级", example = "初一")
        String grade,

        @Schema(description = "就读学校")
        String school,

        @Schema(description = "头像地址")
        String avatarUrl,

        @Schema(description = "监护人姓名")
        String guardianName,

        @Schema(description = "监护人电话")
        String guardianPhone,

        @Schema(description = "状态：1 在读，0 归档", example = "1")
        Integer status,

        @Schema(description = "备注")
        String remark,

        @Schema(description = "创建时间（UTC）")
        OffsetDateTime createdAt,

        @Schema(description = "更新时间（UTC）")
        OffsetDateTime updatedAt
) {

    public static StudentVo from(Student student) {
        return new StudentVo(
                student.getId(),
                student.getTenantId(),
                student.getUserId(),
                student.getStudentNo(),
                student.getName(),
                student.getNickname(),
                student.getGender(),
                student.getBirthDate(),
                student.getGrade(),
                student.getSchool(),
                student.getAvatarUrl(),
                student.getGuardianName(),
                student.getGuardianPhone(),
                student.getStatus(),
                student.getRemark(),
                student.getCreatedAt(),
                student.getUpdatedAt());
    }
}
