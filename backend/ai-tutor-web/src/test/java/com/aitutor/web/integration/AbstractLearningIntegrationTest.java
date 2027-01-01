package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 学习域（科目 / 知识点）集成测试公共辅助方法。
 */
abstract class AbstractLearningIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    protected long createSecondTenantAccount() {
        Long tenantId = jdbcTemplate.queryForObject(
                "INSERT INTO sys_tenant (tenant_code, tenant_name, plan_code, status) "
                        + "VALUES ('tenant-b', '隔离测试租户B', 'FREE', 1) RETURNING id",
                Long.class);
        assertNotNull(tenantId);
        jdbcTemplate.update(
                "INSERT INTO sys_user (tenant_id, username, password_hash, nickname, role_code, status) "
                        + "VALUES (?, 'admin_b', ?, 'B 租户管理员', 'TENANT_ADMIN', 1)",
                tenantId, passwordEncoder.encode("TenantB@123456"));
        return tenantId;
    }

    protected long createUser(long tenantId, String username, String password, String roleCode) {
        Long userId = jdbcTemplate.queryForObject(
                "INSERT INTO sys_user (tenant_id, username, password_hash, nickname, role_code, status) "
                        + "VALUES (?, ?, ?, ?, ?, 1) RETURNING id",
                Long.class, tenantId, username, passwordEncoder.encode(password), username, roleCode);
        assertNotNull(userId);
        return userId;
    }

    protected long demoTenantId() {
        Long tenantId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_tenant WHERE tenant_code = 'demo'", Long.class);
        assertNotNull(tenantId);
        return tenantId;
    }

    protected String createDemoUserToken(String username, String roleCode) throws Exception {
        String password = "User@123456";
        createUser(demoTenantId(), username, password, roleCode);
        return login("demo", username, password);
    }

    protected JsonNode readData(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body).path("data");
    }

    protected long createSubject(String token, String code, String name, String stage,
                                 int gradeMin, int gradeMax) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("subjectCode", code);
        payload.put("subjectName", name);
        payload.put("educationStage", stage);
        payload.put("gradeMin", gradeMin);
        payload.put("gradeMax", gradeMax);
        MvcResult result = mockMvc.perform(post("/api/subjects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return readData(result).path("id").asLong();
    }

    protected long createPoint(String token, long subjectId, Long parentId, String code, String name,
                               int gradeMin, int gradeMax) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("subjectId", subjectId);
        payload.put("parentId", parentId);
        payload.put("pointCode", code);
        payload.put("pointName", name);
        payload.put("gradeMin", gradeMin);
        payload.put("gradeMax", gradeMax);
        MvcResult result = mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return readData(result).path("id").asLong();
    }
}
