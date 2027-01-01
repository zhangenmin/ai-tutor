package com.aitutor.common.exception;

import com.aitutor.common.api.ResultCode;

/**
 * 可预期的业务异常。
 * <p>Service 层在业务规则不满足时抛出，由 {@link GlobalExceptionHandler} 统一转换为
 * {@link com.aitutor.common.api.ApiResponse}，不打印完整堆栈，避免污染错误日志。
 */
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(ResultCode resultCode) {
        this(resultCode.getCode(), resultCode.getMessage());
    }

    public BusinessException(ResultCode resultCode, String message) {
        this(resultCode.getCode(), message);
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
