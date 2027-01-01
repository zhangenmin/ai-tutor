package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 集成测试基类：使用一次性 PostgreSQL 容器执行 Flyway 迁移并提供真实 Spring 上下文。
 * <p>容器为静态单例，同一 JVM 中的测试类共享同一个数据库实例；
 * JWT 密钥、数据源等通过 {@link DynamicPropertySource} 覆盖，不依赖仓库根目录的 .env。
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class AbstractIntegrationTest {

    private static final String TEST_JWT_SECRET =
            "ai-tutor-integration-test-jwt-secret-key-with-at-least-64-bytes-2026-01";

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("ai_tutor_test")
            .withUsername("ai_tutor")
            .withPassword("ai_tutor_test_password");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("ai-tutor.security.jwt.secret", () -> TEST_JWT_SECRET);
        registry.add("ai-tutor.security.jwt.expire-minutes", () -> "30");
        // 集成测试不依赖 MinIO：清空凭证后 MinioBucketInitializer 会自动跳过建桶
        registry.add("ai-tutor.file.minio.access-key", () -> "");
        registry.add("ai-tutor.file.minio.secret-key", () -> "");
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    protected String bearer(String token) {
        return "Bearer " + token;
    }

    /**
     * 调用真实登录接口获取 JWT，供后续受保护接口使用。
     */
    protected String login(String tenantCode, String username, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginPayload(tenantCode, username, password))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(body).path("data").path("token").asText();
    }

    protected String demoAdminToken() throws Exception {
        return login("demo", "admin", "Admin@123456");
    }

    protected HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, bearer(token));
        return headers;
    }

    protected record LoginPayload(String tenantCode, String username, String password) {
    }
}
