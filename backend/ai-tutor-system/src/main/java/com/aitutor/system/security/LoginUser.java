package com.aitutor.system.security;

import java.security.Principal;

/**
 * 已认证用户在 SecurityContext 中的主体对象，来源于 JWT 载荷。
 *
 * @param userId   用户 ID
 * @param tenantId 租户 ID
 * @param username 用户名
 * @param roleCode 角色编码，如 TENANT_ADMIN
 */
public record LoginUser(Long userId, Long tenantId, String username, String roleCode) implements Principal {

    @Override
    public String getName() {
        return username;
    }
}
