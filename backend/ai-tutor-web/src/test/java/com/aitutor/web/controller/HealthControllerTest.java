package com.aitutor.web.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.common.module.ModuleDescriptor;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HealthControllerTest {

    private HealthController newController(JdbcTemplate jdbcTemplate) {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.application.name", "ai-tutor-backend");
        List<ModuleDescriptor> modules = List.of(
                new ModuleDescriptor("ai-tutor-student", "student"),
                new ModuleDescriptor("ai-tutor-system", "system"));
        return new HealthController(jdbcTemplate, environment, modules, "1.0.0");
    }

    @Test
    void shouldReportUpWhenDatabaseReachable() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject("SELECT 1", Integer.class)).thenReturn(1);

        ResponseEntity<ApiResponse<HealthController.HealthInfo>> response = newController(jdbcTemplate).health();

        assertEquals(200, response.getStatusCode().value());
        ApiResponse<HealthController.HealthInfo> body = response.getBody();
        assertNotNull(body);
        assertEquals(200, body.code());
        assertNotNull(body.data());
        assertEquals("UP", body.data().status());
        assertEquals("UP", body.data().database().status());
        assertEquals("ai-tutor-backend", body.data().service());
        assertEquals("1.0.0", body.data().version());
        assertTrue(body.data().database().latencyMs() >= 0);
        // 模块列表按名称排序
        assertEquals("ai-tutor-student", body.data().modules().get(0).name());
        assertEquals(2, body.data().modules().size());
    }

    @Test
    void shouldReportDownWith503WhenDatabaseUnreachable() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject("SELECT 1", Integer.class))
                .thenThrow(new DataAccessResourceFailureException("database down"));

        ResponseEntity<ApiResponse<HealthController.HealthInfo>> response = newController(jdbcTemplate).health();

        assertEquals(503, response.getStatusCode().value());
        ApiResponse<HealthController.HealthInfo> body = response.getBody();
        assertNotNull(body);
        assertEquals(503, body.code());
        assertNotNull(body.data());
        assertEquals("DOWN", body.data().status());
        assertEquals("DOWN", body.data().database().status());
    }
}
