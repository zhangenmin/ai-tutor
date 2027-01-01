package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.util.Map;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 学生档案接口集成测试：CRUD、参数校验、逻辑删除、认证与跨租户隔离。
 * <p>每个测试运行在测试事务中并在结束后回滚，不会污染数据库。
 */
@Transactional
class StudentControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private JsonNode createStudent(String token, String json) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return readData(result);
    }

    private JsonNode readData(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body).path("data");
    }

    private long createSecondTenantAccount() {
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

    @Test
    void listShouldReturnSeedStudentForDemoTenant() throws Exception {
        String token = demoAdminToken();

        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.records", hasSize(1)))
                .andExpect(jsonPath("$.data.records[0].id").value(1))
                .andExpect(jsonPath("$.data.records[0].tenantId").value(1))
                .andExpect(jsonPath("$.data.records[0].studentNo").value("S20260001"))
                .andExpect(jsonPath("$.data.records[0].name").value("林小满"))
                .andExpect(jsonPath("$.data.records[0].gender").value(2))
                .andExpect(jsonPath("$.data.records[0].grade").value("初一"))
                .andExpect(jsonPath("$.data.records[0].status").value(1));
    }

    @Test
    void listShouldSupportKeywordGradeAndStatusFilters() throws Exception {
        String token = demoAdminToken();

        mockMvc.perform(get("/api/students").param("keyword", "林")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/students").param("keyword", "13800000000")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].studentNo").value("S20260001"));
        mockMvc.perform(get("/api/students").param("keyword", "不存在的关键字")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.records", hasSize(0)));

        mockMvc.perform(get("/api/students").param("grade", "初一")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/students").param("grade", "初二")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(get("/api/students").param("status", "1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/students").param("status", "0")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void createShouldAssignTenantFromAuthContextAndApplyDefaults() throws Exception {
        String token = demoAdminToken();

        JsonNode created = createStudent(token, """
                {"studentNo":"S20260002","name":"测试学生","grade":"初一"}
                """);
        long id = created.path("id").asLong();
        assertTrue(id > 1);
        assertEquals(1L, created.path("tenantId").asLong());
        assertEquals("S20260002", created.path("studentNo").asText());
        assertEquals("测试学生", created.path("name").asText());
        assertEquals(0, created.path("gender").asInt());
        assertEquals(1, created.path("status").asInt());
        assertTrue(created.path("nickname").isMissingNode());
        assertTrue(created.path("createdAt").asText().length() > 0);
        assertTrue(created.path("updatedAt").asText().length() > 0);

        // tenant_id 与审计字段由后端根据认证上下文与框架自动写入，而不是来自请求体
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT tenant_id, created_by, updated_by, gender, status FROM student WHERE id = ?", id);
        assertEquals(1L, ((Number) row.get("tenant_id")).longValue());
        assertEquals(1L, ((Number) row.get("created_by")).longValue());
        assertEquals(1L, ((Number) row.get("updated_by")).longValue());
        assertEquals(0, ((Number) row.get("gender")).intValue());
        assertEquals(1, ((Number) row.get("status")).intValue());

        mockMvc.perform(get("/api/students/{id}", id).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("测试学生"));
        mockMvc.perform(get("/api/students").param("keyword", "测试学生")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(id));
    }

    @Test
    void createShouldRejectDuplicateStudentNoWithinTenant() throws Exception {
        String token = demoAdminToken();

        mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentNo":"S20260001","name":"重复学号"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("学号已存在：S20260001"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void createShouldValidateRequestFields() throws Exception {
        String token = demoAdminToken();

        mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentNo":" ","name":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", allOf(
                        containsString("studentNo: 学号不能为空"),
                        containsString("name: 姓名不能为空"))));

        mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentNo":"S20260003","name":"非法字段","gender":9,
                                 "birthDate":"2999-01-01","status":2}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", allOf(
                        containsString("gender: 性别取值只能为 0/1/2"),
                        containsString("birthDate: 出生日期必须早于今天"),
                        containsString("status: 状态取值只能为 0/1"))));
    }

    @Test
    void updateShouldRefreshFieldsClearOptionalValuesAndKeepStatusWhenNull() throws Exception {
        String token = demoAdminToken();

        JsonNode created = createStudent(token, """
                {"studentNo":"S20260004","name":"待更新学生","nickname":"小待","gender":1,
                 "birthDate":"2014-01-02","grade":"初一","school":"原学校",
                 "guardianName":"原家长","guardianPhone":"13900000001","status":0,"remark":"原备注"}
                """);
        long id = created.path("id").asLong();

        // PUT 为全量更新：未提交的可选字段会被清空；status 为 null 时保持原值 0
        mockMvc.perform(put("/api/students/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentNo":"S20260004","name":"已更新学生","grade":"初二"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id))
                .andExpect(jsonPath("$.data.name").value("已更新学生"))
                .andExpect(jsonPath("$.data.grade").value("初二"))
                .andExpect(jsonPath("$.data.gender").value(1))
                .andExpect(jsonPath("$.data.status").value(0))
                .andExpect(jsonPath("$.data.nickname").doesNotExist())
                .andExpect(jsonPath("$.data.birthDate").doesNotExist())
                .andExpect(jsonPath("$.data.school").doesNotExist())
                .andExpect(jsonPath("$.data.guardianName").doesNotExist())
                .andExpect(jsonPath("$.data.guardianPhone").doesNotExist())
                .andExpect(jsonPath("$.data.remark").doesNotExist());

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT tenant_id, updated_by, status, nickname, remark, birth_date, created_at, updated_at "
                        + "FROM student WHERE id = ?", id);
        assertEquals(1L, ((Number) row.get("tenant_id")).longValue());
        assertEquals(1L, ((Number) row.get("updated_by")).longValue());
        assertEquals(0, ((Number) row.get("status")).intValue());
        assertNull(row.get("nickname"));
        assertNull(row.get("remark"));
        assertNull(row.get("birth_date"));
        Timestamp createdAt = (Timestamp) row.get("created_at");
        Timestamp updatedAt = (Timestamp) row.get("updated_at");
        assertFalse(updatedAt.before(createdAt));

        // 显式传入 status 时才修改状态
        mockMvc.perform(put("/api/students/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentNo":"S20260004","name":"已更新学生","grade":"初二","status":1}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(1));

        // 修改后的学号与其他学生冲突时返回 409
        mockMvc.perform(put("/api/students/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentNo":"S20260001","name":"已更新学生"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("学号已存在：S20260001"));
    }

    @Test
    void deleteShouldBeLogicalAndAllowStudentNoReuse() throws Exception {
        String token = demoAdminToken();

        JsonNode created = createStudent(token, """
                {"studentNo":"S20260005","name":"待删除学生"}
                """);
        long id = created.path("id").asLong();

        mockMvc.perform(delete("/api/students/{id}", id).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").doesNotExist());

        mockMvc.perform(get("/api/students/{id}", id).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("学生不存在"));
        mockMvc.perform(get("/api/students").param("keyword", "待删除学生")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        // 逻辑删除：记录仍存在且 deleted = 1
        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT deleted FROM student WHERE id = ?", id);
        assertEquals(1, ((Number) row.get("deleted")).intValue());

        // 部分唯一索引带 WHERE deleted = 0，删除后同一学号可重新使用
        JsonNode recreated = createStudent(token, """
                {"studentNo":"S20260005","name":"复用学号的新学生"}
                """);
        assertTrue(recreated.path("id").asLong() != id);
        assertEquals("复用学号的新学生", recreated.path("name").asText());

        mockMvc.perform(delete("/api/students/{id}", 999999L).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("学生不存在"));
        mockMvc.perform(get("/api/students/{id}", 999999L).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void protectedEndpointsShouldRejectMissingOrInvalidToken() throws Exception {
        mockMvc.perform(get("/api/students"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, "Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(post("/api/students")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentNo":"S20260006","name":"未认证"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(delete("/api/students/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void tenantShouldNotReadUpdateOrDeleteAnotherTenantsStudent() throws Exception {
        createSecondTenantAccount();
        String tokenB = login("tenant-b", "admin_b", "TenantB@123456");

        // 租户 B 看不到租户 A（demo）的种子学生
        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.records", hasSize(0)));

        // 即使猜测到学生 ID，跨租户读取/修改/删除均返回 404
        mockMvc.perform(get("/api/students/1").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("学生不存在"));
        mockMvc.perform(put("/api/students/1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentNo":"S20260001","name":"越权修改","status":0}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("学生不存在"));
        mockMvc.perform(delete("/api/students/1").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("学生不存在"));

        // 租户 A 的数据保持完好
        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, bearer(demoAdminToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].name").value("林小满"))
                .andExpect(jsonPath("$.data.records[0].status").value(1))
                .andExpect(jsonPath("$.data.records[0].studentNo").value("S20260001"));

        // 租户 B 当前用户信息来自自己的租户上下文
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantCode").value("tenant-b"))
                .andExpect(jsonPath("$.data.tenantName").value("隔离测试租户B"))
                .andExpect(jsonPath("$.data.username").value("admin_b"));
    }

    @Test
    void tenantScopeShouldComeFromTokenRatherThanClientParameters() throws Exception {
        long tenantBId = createSecondTenantAccount();
        String tokenB = login("tenant-b", "admin_b", "TenantB@123456");
        String tokenA = demoAdminToken();

        // 学号在不同租户内可以重复；新学生的 tenant_id 由令牌上下文决定
        JsonNode studentB = createStudent(tokenB, """
                {"studentNo":"S20260001","name":"B 租户学生","grade":"初一"}
                """);
        long studentBId = studentB.path("id").asLong();
        assertEquals(tenantBId, studentB.path("tenantId").asLong());
        assertEquals("B 租户学生", studentB.path("name").asText());

        // 客户端伪造 tenantId 参数或请求头不会改变数据范围：租户 B 仍只能看到自己的学生
        mockMvc.perform(get("/api/students")
                        .param("tenantId", "1")
                        .header("X-Tenant-Id", "1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(studentBId))
                .andExpect(jsonPath("$.data.records[0].tenantId").value(tenantBId))
                .andExpect(jsonPath("$.data.records[0].name").value("B 租户学生"));

        mockMvc.perform(get("/api/students").param("keyword", "林")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        // 租户 A 仍只能看到自己的种子学生，无法访问租户 B 的学生
        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(1))
                .andExpect(jsonPath("$.data.records[0].name").value("林小满"));
        mockMvc.perform(get("/api/students/{id}", studentBId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/students/{id}", studentBId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isNotFound());

        // 数据库层面确认两个租户各自拥有自己的同名（同学生号）记录
        Map<String, Object> rowB = jdbcTemplate.queryForMap(
                "SELECT tenant_id, deleted FROM student WHERE id = ?", studentBId);
        assertEquals(tenantBId, ((Number) rowB.get("tenant_id")).longValue());
        assertEquals(0, ((Number) rowB.get("deleted")).intValue());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM student WHERE id = 1 AND tenant_id = 1 AND deleted = 0 AND name = '林小满'",
                Integer.class));
    }
}
