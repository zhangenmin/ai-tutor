package com.aitutor.common.api;

import org.slf4j.MDC;

import java.io.Serializable;

/**
 * 统一 API 响应体。
 *
 * <pre>
 * {
 *   "code": 200,
 *   "message": "操作成功",
 *   "data": { ... },
 *   "traceId": "9f1c...",
 *   "timestamp": 1767000000000
 * }
 * </pre>
 *
 * @param code      业务状态码，与 HTTP 状态码对齐
 * @param message   可读的结果说明
 * @param data      业务数据，失败时通常为空
 * @param traceId   本次请求的链路追踪 ID，与响应头 X-Request-Id 一致
 * @param timestamp 服务端时间戳（毫秒）
 */
public record ApiResponse<T>(int code, String message, T data, String traceId, long timestamp) implements Serializable {

    private static final String TRACE_ID_MDC_KEY = "traceId";

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(
                ResultCode.SUCCESS.getCode(),
                ResultCode.SUCCESS.getMessage(),
                data,
                currentTraceId(),
                System.currentTimeMillis());
    }

    public static ApiResponse<Void> success() {
        return success(null);
    }

    public static <T> ApiResponse<T> error(ResultCode resultCode) {
        return error(resultCode, resultCode.getMessage(), null);
    }

    public static <T> ApiResponse<T> error(ResultCode resultCode, String message) {
        return error(resultCode, message, null);
    }

    /**
     * 构造携带数据的失败响应，例如健康检查降级时仍需返回诊断信息。
     */
    public static <T> ApiResponse<T> error(ResultCode resultCode, String message, T data) {
        return new ApiResponse<>(resultCode.getCode(), message, data, currentTraceId(), System.currentTimeMillis());
    }

    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null, currentTraceId(), System.currentTimeMillis());
    }

    private static String currentTraceId() {
        return MDC.get(TRACE_ID_MDC_KEY);
    }
}
