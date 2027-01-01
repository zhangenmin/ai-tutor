package com.aitutor.common.web;

import com.aitutor.common.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 最外层请求过滤器的职责：
 * <ol>
 *     <li>为每个请求生成或透传 {@code X-Request-Id}，写入 MDC 与响应头，日志模板统一输出 traceId；</li>
 *     <li>请求结束后输出一条访问日志（方法、路径、状态码、耗时、租户、用户）；</li>
 *     <li>在 finally 中统一清理 TenantContext 与 MDC，保证线程复用安全。</li>
 * </ol>
 * 该过滤器顺序为最高优先级，位于 Spring Security 过滤器链之外，
 * 因此安全组件与业务代码的日志都能带上 traceId。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    public static final String TRACE_ID_MDC_KEY = "traceId";
    public static final String TENANT_ID_MDC_KEY = "tenantId";
    public static final String USER_ID_MDC_KEY = "userId";
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    private static final Logger log = LoggerFactory.getLogger(TraceIdFilter.class);
    private static final int MAX_TRACE_ID_LENGTH = 64;
    private static final Pattern SAFE_TRACE_ID = Pattern.compile("[A-Za-z0-9._-]+");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String traceId = resolveTraceId(request);
        MDC.put(TRACE_ID_MDC_KEY, traceId);
        request.setAttribute(TRACE_ID_MDC_KEY, traceId);
        response.setHeader(REQUEST_ID_HEADER, traceId);

        long startNanos = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long costMillis = (System.nanoTime() - startNanos) / 1_000_000;
            log.info("HTTP {} {} -> {} ({} ms) tenantId={} userId={}", request.getMethod(), request.getRequestURI(),
                    response.getStatus(), costMillis, TenantContext.getTenantId(), TenantContext.getUserId());
            TenantContext.clear();
            MDC.clear();
        }
    }

    private String resolveTraceId(HttpServletRequest request) {
        String header = request.getHeader(REQUEST_ID_HEADER);
        if (StringUtils.hasText(header)) {
            String candidate = header.trim();
            if (candidate.length() <= MAX_TRACE_ID_LENGTH && SAFE_TRACE_ID.matcher(candidate).matches()) {
                return candidate;
            }
        }
        return UUID.randomUUID().toString().replace("-", "");
    }
}
