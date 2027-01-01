package com.aitutor.system.security;

import com.aitutor.common.tenant.TenantContext;
import com.aitutor.common.web.TraceIdFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * JWT 认证过滤器（仅注册在 Spring Security 过滤器链中，不重复注册为 Servlet Filter）。
 * <p>验签成功后：
 * <ul>
 *     <li>将 {@link LoginUser} 写入 SecurityContext；</li>
 *     <li>将租户与用户信息写入 {@link TenantContext}，供 MyBatis-Plus 租户拦截器使用；</li>
 *     <li>将 tenantId / userId 写入 MDC，供日志模板输出。</li>
 * </ul>
 * 令牌无效时不直接返回错误，而是保持匿名状态，由受保护接口的认证入口统一返回 401。
 * 上下文清理由最外层 {@link TraceIdFilter} 在请求结束时统一完成。
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(header) && header.startsWith(BEARER_PREFIX)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            jwtTokenProvider.parseToken(token).ifPresent(user -> authenticate(request, user));
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request, LoginUser user) {
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.roleCode())));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        TenantContext.set(new TenantContext.TenantInfo(
                user.tenantId(), user.userId(), user.username(), user.roleCode()));
        MDC.put(TraceIdFilter.TENANT_ID_MDC_KEY, String.valueOf(user.tenantId()));
        MDC.put(TraceIdFilter.USER_ID_MDC_KEY, String.valueOf(user.userId()));
    }
}
