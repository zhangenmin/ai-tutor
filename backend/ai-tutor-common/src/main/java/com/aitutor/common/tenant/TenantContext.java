package com.aitutor.common.tenant;

import com.aitutor.common.api.ResultCode;
import com.aitutor.common.exception.BusinessException;

/**
 * 当前请求的租户上下文（ThreadLocal）。
 * <p>由 JWT 认证过滤器在验签成功后写入，MyBatis-Plus 租户拦截器读取 tenantId
 * 自动为 SQL 追加 {@code tenant_id} 条件；请求结束时由最外层 TraceIdFilter 统一清理，
 * 防止线程复用导致租户串数据。
 * <p>非 Web 线程（定时任务、消息消费等）必须显式调用 {@link #set(TenantInfo)} 并在 finally 中
 * 调用 {@link #clear()}。
 */
public final class TenantContext {

    private static final ThreadLocal<TenantInfo> HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(TenantInfo info) {
        HOLDER.set(info);
    }

    public static TenantInfo get() {
        return HOLDER.get();
    }

    /**
     * @return 当前租户 ID；未设置上下文时返回 null，不抛异常（用于日志等非强制场景）
     */
    public static Long getTenantId() {
        TenantInfo info = HOLDER.get();
        return info == null ? null : info.tenantId();
    }

    /**
     * @return 当前用户 ID；未设置上下文时返回 null
     */
    public static Long getUserId() {
        TenantInfo info = HOLDER.get();
        return info == null ? null : info.userId();
    }

    /**
     * @return 当前租户 ID；缺失时抛出 401 业务异常，避免在无租户上下文时执行受保护的数据访问
     */
    public static long getRequiredTenantId() {
        TenantInfo info = HOLDER.get();
        if (info == null || info.tenantId() == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "缺少租户上下文，请先登录");
        }
        return info.tenantId();
    }

    public static void clear() {
        HOLDER.remove();
    }

    /**
     * 租户上下文快照。
     *
     * @param tenantId 租户 ID
     * @param userId   用户 ID
     * @param username 用户名
     * @param roleCode 角色编码
     */
    public record TenantInfo(Long tenantId, Long userId, String username, String roleCode) {
    }
}
