package com.aitutor.common.api;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiResponseTest {

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void successShouldUseUnifiedCodeAndTraceId() {
        MDC.put("traceId", "trace-unit-test");

        ApiResponse<String> response = ApiResponse.success("ok");

        assertEquals(200, response.code());
        assertEquals("操作成功", response.message());
        assertEquals("ok", response.data());
        assertEquals("trace-unit-test", response.traceId());
        assertTrue(response.timestamp() > 0);
    }

    @Test
    void errorShouldKeepCustomCodeAndMessage() {
        MDC.put("traceId", "trace-error-test");

        ApiResponse<Void> response = ApiResponse.error(ResultCode.NOT_FOUND, "学生不存在");

        assertEquals(404, response.code());
        assertEquals("学生不存在", response.message());
        assertNull(response.data());
        assertEquals("trace-error-test", response.traceId());
    }

    @Test
    void errorWithDataShouldCarryDiagnosticPayload() {
        ApiResponse<String> response = ApiResponse.error(ResultCode.SERVICE_UNAVAILABLE, "服务降级", "db down");

        assertEquals(503, response.code());
        assertEquals("db down", response.data());
    }

    @Test
    void pageResponseShouldHandleNullRecords() {
        PageResponse<String> page = PageResponse.of(null, 0, 1, 10);

        assertTrue(page.records().isEmpty());
        assertEquals(0, page.total());
        assertEquals(1, page.page());
        assertEquals(10, page.size());
    }
}
