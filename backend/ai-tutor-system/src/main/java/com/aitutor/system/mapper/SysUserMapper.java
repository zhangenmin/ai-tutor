package com.aitutor.system.mapper;

import com.aitutor.system.entity.SysUser;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.OffsetDateTime;

/**
 * 用户表 Mapper。
 * <p>常规 CRUD 继承自 {@link BaseMapper}，由租户拦截器自动追加 tenant_id 条件；
 * 登录场景发生在认证之前、尚无租户上下文，因此以下两个方法显式忽略租户拦截器，
 * 并在 SQL 中手动限定 tenant_id，保证跨租户隔离。
 */
public interface SysUserMapper extends BaseMapper<SysUser> {

    @InterceptorIgnore(tenantLine = "true")
    @Select("""
            SELECT id, tenant_id, username, password_hash, nickname, email, phone, avatar_url,
                   role_code, status, last_login_at, created_by, updated_by, created_at, updated_at, deleted
            FROM sys_user
            WHERE tenant_id = #{tenantId}
              AND username = #{username}
              AND deleted = 0
            LIMIT 1
            """)
    SysUser selectForLogin(@Param("tenantId") Long tenantId, @Param("username") String username);

    @InterceptorIgnore(tenantLine = "true")
    @Update("""
            UPDATE sys_user
            SET last_login_at = #{lastLoginAt},
                updated_at = #{lastLoginAt}
            WHERE id = #{id}
              AND tenant_id = #{tenantId}
              AND deleted = 0
            """)
    int updateLastLoginAt(@Param("id") Long id,
                          @Param("tenantId") Long tenantId,
                          @Param("lastLoginAt") OffsetDateTime lastLoginAt);
}
