package com.aitutor.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 登录成功响应。
 *
 * @param token     JWT 访问令牌
 * @param tokenType 令牌类型，固定为 Bearer
 * @param expiresIn 有效期（秒）
 * @param user      当前用户信息
 */
@Schema(description = "登录响应")
public record LoginResponse(

        @Schema(description = "JWT 访问令牌")
        String token,

        @Schema(description = "令牌类型", example = "Bearer")
        String tokenType,

        @Schema(description = "有效期（秒）", example = "7200")
        long expiresIn,

        @Schema(description = "当前用户信息")
        UserInfo user
) {
}
