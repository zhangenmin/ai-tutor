package com.aitutor.web.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.common.api.ResultCode;
import com.aitutor.common.module.ModuleDescriptor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;

/**
 * 健康检查接口（公开访问）。
 * <p>返回服务状态、版本、数据库连通性与已装配的后端模块列表；
 * 数据库不可用时返回 HTTP 503，并在 data 中携带诊断信息，便于容器编排与监控系统识别。
 */
@RestController
@RequestMapping("/api")
@Tag(name = "健康检查", description = "服务存活与依赖状态检查（公开接口）")
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);
    private static final String STATUS_UP = "UP";
    private static final String STATUS_DOWN = "DOWN";

    private final JdbcTemplate jdbcTemplate;
    private final Environment environment;
    private final List<ModuleDescriptor> moduleDescriptors;
    private final String version;

    public HealthController(JdbcTemplate jdbcTemplate,
                            Environment environment,
                            List<ModuleDescriptor> moduleDescriptors,
                            @Value("${ai-tutor.version:1.0.0}") String version) {
        this.jdbcTemplate = jdbcTemplate;
        this.environment = environment;
        this.moduleDescriptors = moduleDescriptors;
        this.version = version;
    }

    @GetMapping("/health")
    @Operation(summary = "健康检查", description = "返回服务状态、数据库连通性与已装配的后端模块列表")
    public ResponseEntity<ApiResponse<HealthInfo>> health() {
        DatabaseHealth database = checkDatabase();
        boolean up = STATUS_UP.equals(database.status());

        List<ModuleDescriptor> modules = moduleDescriptors.stream()
                .sorted(Comparator.comparing(ModuleDescriptor::name))
                .toList();
        HealthInfo info = new HealthInfo(
                up ? STATUS_UP : STATUS_DOWN,
                environment.getProperty("spring.application.name", "ai-tutor-backend"),
                version,
                OffsetDateTime.now(ZoneOffset.UTC),
                database,
                modules);

        if (up) {
            return ResponseEntity.ok(ApiResponse.success(info));
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.error(ResultCode.SERVICE_UNAVAILABLE, "数据库不可用，服务处于降级状态", info));
    }

    private DatabaseHealth checkDatabase() {
        long startNanos = System.nanoTime();
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return new DatabaseHealth(STATUS_UP, elapsedMillis(startNanos));
        } catch (Exception ex) {
            log.error("数据库健康检查失败: {}", ex.getMessage());
            return new DatabaseHealth(STATUS_DOWN, elapsedMillis(startNanos));
        }
    }

    private long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    /**
     * 数据库连通性检查结果。
     */
    public record DatabaseHealth(String status, long latencyMs) {
    }

    /**
     * 健康检查响应数据。
     */
    public record HealthInfo(
            String status,
            String service,
            String version,
            OffsetDateTime timestamp,
            DatabaseHealth database,
            List<ModuleDescriptor> modules) {
    }
}
