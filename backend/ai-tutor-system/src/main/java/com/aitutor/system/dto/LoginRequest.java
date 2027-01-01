package com.aitutor.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 登录请求参数。
 */
@Schema(description = "登录请求")
public record LoginRequest(

        @Schema(description = "租户编码", example = "demo")
        @NotBlank(message = "租户编码不能为空")
        @Size(max = 64, message = "租户编码长度不能超过 64 个字符")
        String tenantCode,

        @Schema(description = "用户名", example = "admin")
        @NotBlank(message = "用户名不能为空")
        @Size(max = 64, message = "用户名长度不能超过 64 个字符")
        String username,

        @Schema(description = "密码")
        @NotBlank(message = "密码不能为空")
        @Size(max = 100, message = "密码长度不能超过 100 个字符")
        String password
) {
}
