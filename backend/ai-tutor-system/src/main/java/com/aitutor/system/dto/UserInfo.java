package com.aitutor.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 当前登录用户的对外信息（不包含密码哈希等敏感字段）。
 */
@Schema(description = "用户信息")
public record UserInfo(

        @Schema(description = "用户 ID", example = "1")
        Long id,

        @Schema(description = "租户 ID", example = "1")
        Long tenantId,

        @Schema(description = "租户编码", example = "demo")
        String tenantCode,

        @Schema(description = "租户名称", example = "AI 私教演示租户")
        String tenantName,

        @Schema(description = "用户名", example = "admin")
        String username,

        @Schema(description = "昵称", example = "林老师")
        String nickname,

        @Schema(description = "邮箱", example = "admin@aitutor.local")
        String email,

        @Schema(description = "角色编码", example = "TENANT_ADMIN")
        String roleCode
) {
}
