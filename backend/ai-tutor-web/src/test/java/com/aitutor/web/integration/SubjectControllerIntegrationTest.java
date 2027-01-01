package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 科目接口集成测试：CRUD、学段/年级筛选、启停、删除保护、参数校验与跨租户隔离。
 */
@Transactional
class SubjectControllerIntegrationTest extends AbstractLearningIntegrationTest {

    @Test
    void createUpdateStatusAndFiltersShouldWork() throws Exception {
        String token = demoAdminToken();

        MvcResult createResult = mockMvc.perform(post("/api/subjects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectCode":"MATH","subjectName":"数学","educationStage":"JUNIOR",
                                 "gradeMin":7,"gradeMax":9,"description":"初中数学"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.subjectCode").value("MATH"))
                .andExpect(jsonPath("$.data.subjectName").value("数学"))
                .andExpect(jsonPath("$.data.educationStage").value("JUNIOR"))
                .andExpect(jsonPath("$.data.gradeMin").value(7))
                .andExpect(jsonPath("$.data.gradeMax").value(9))
                .andExpect(jsonPath("$.data.description").value("初中数学"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.createdAt").isNotEmpty())
                .andReturn();
        long mathId = readData(createResult).path("id").asLong();

        // tenant_id 与审计字段由框架/认证上下文自动写入
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT tenant_id, created_by, updated_by FROM subject WHERE id = ?", mathId);
        assertEquals(1L, ((Number) row.get("tenant_id")).longValue());
        assertEquals(1L, ((Number) row.get("created_by")).longValue());
        assertEquals(1L, ((Number) row.get("updated_by")).longValue());

        long chineseId = createSubject(token, "CHN", "语文", "PRIMARY", 1, 6);
        long physicsId = createSubject(token, "PHY", "物理", "SENIOR", 10, 12);

        // 默认列表按创建时间倒序
        mockMvc.perform(get("/api/subjects").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.records", hasSize(3)))
                .andExpect(jsonPath("$.data.records[0].id").value(physicsId))
                .andExpect(jsonPath("$.data.records[1].id").value(chineseId))
                .andExpect(jsonPath("$.data.records[2].id").value(mathId));

        // 关键字匹配编码、名称、描述
        mockMvc.perform(get("/api/subjects").param("keyword", "数学")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(mathId));
        mockMvc.perform(get("/api/subjects").param("keyword", "PHY")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(physicsId));
        mockMvc.perform(get("/api/subjects").param("keyword", "暂无匹配")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.records", hasSize(0)));

        // 学段筛选
        mockMvc.perform(get("/api/subjects").param("educationStage", "JUNIOR")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(mathId));

        // 年级筛选命中 grade_min..grade_max 区间
        mockMvc.perform(get("/api/subjects").param("grade", "8")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(mathId));
        mockMvc.perform(get("/api/subjects").param("grade", "1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(chineseId));
        mockMvc.perform(get("/api/subjects").param("grade", "10")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(physicsId));
        mockMvc.perform(get("/api/subjects").param("grade", "13")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        // 更新：修改名称与编码，清空描述，status 为空保持原值
        mockMvc.perform(put("/api/subjects/{id}", mathId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectCode":"MATH2","subjectName":"初中数学","educationStage":"JUNIOR",
                                 "gradeMin":7,"gradeMax":9,"description":"  "}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subjectCode").value("MATH2"))
                .andExpect(jsonPath("$.data.subjectName").value("初中数学"))
                .andExpect(jsonPath("$.data.description").doesNotExist())
                .andExpect(jsonPath("$.data.status").value(1));

        // 启用/停用
        mockMvc.perform(patch("/api/subjects/{id}/status", mathId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(0));

        mockMvc.perform(get("/api/subjects").param("status", "0")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(mathId));

        // options 只返回启用科目，并按最低年级、ID 升序
        mockMvc.perform(get("/api/subjects/options").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].id").value(chineseId))
                .andExpect(jsonPath("$.data[1].id").value(physicsId));

        // 恢复启用后再删除（逻辑删除），删除后编码可复用
        mockMvc.perform(patch("/api/subjects/{id}/status", mathId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":1}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/subjects/{id}", mathId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/api/subjects/{id}", mathId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM subject WHERE id = ?", Integer.class, mathId));

        long recreatedId = createSubject(token, "MATH2", "复用编码数学", "JUNIOR", 7, 9);
        assertTrue(recreatedId != mathId);
        mockMvc.perform(delete("/api/subjects/{id}", 999999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));
    }

    @Test
    void createShouldValidateFieldsStageAndDuplicateCode() throws Exception {
        String token = demoAdminToken();
        long mathId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);

        mockMvc.perform(post("/api/subjects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectCode":" ","subjectName":"","educationStage":"","gradeMin":null,"gradeMax":null}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", allOf(
                        containsString("subjectCode: 科目编码不能为空"),
                        containsString("subjectName: 科目名称不能为空"),
                        containsString("educationStage: 学段不能为空"),
                        containsString("gradeMin: 最低年级不能为空"),
                        containsString("gradeMax: 最高年级不能为空"))));

        mockMvc.perform(post("/api/subjects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectCode":"数学!","subjectName":"数学","educationStage":"COLLEGE",
                                 "gradeMin":1,"gradeMax":6,"status":2}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", allOf(
                        containsString("subjectCode: 科目编码只能包含字母、数字、下划线和短横线"),
                        containsString("educationStage: 学段取值只能为 PRIMARY/JUNIOR/SENIOR"),
                        containsString("status: 状态取值只能为 0/1"))));

        // 年级倒挂
        mockMvc.perform(post("/api/subjects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectCode":"BAD1","subjectName":"非法年级","educationStage":"JUNIOR",
                                 "gradeMin":9,"gradeMax":7}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("最低年级不能大于最高年级"));

        // 学段与年级范围不匹配
        mockMvc.perform(post("/api/subjects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectCode":"BAD2","subjectName":"学段不匹配","educationStage":"PRIMARY",
                                 "gradeMin":7,"gradeMax":9}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("学段不匹配：小学年级范围为 1-6"));

        // 重复编码
        mockMvc.perform(post("/api/subjects")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectCode":"MATH","subjectName":"重复数学","educationStage":"JUNIOR",
                                 "gradeMin":7,"gradeMax":9}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("科目编码已存在：MATH"));

        // 更新时编码与其他科目冲突
        long otherId = createSubject(token, "CHN", "语文", "PRIMARY", 1, 6);
        mockMvc.perform(put("/api/subjects/{id}", otherId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectCode":"MATH","subjectName":"语文","educationStage":"PRIMARY",
                                 "gradeMin":1,"gradeMax":6}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("科目编码已存在：MATH"));
        assertTrue(mathId > 0);
    }

    @Test
    void deleteShouldBeProtectedWhenSubjectHasKnowledgePoints() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(token, subjectId, null, "MATH-7-01", "有理数", 7, 7);

        mockMvc.perform(delete("/api/subjects/{id}", subjectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("科目下存在知识点，无法删除"));

        mockMvc.perform(get("/api/subjects/{id}", subjectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT deleted FROM subject WHERE id = ?", Integer.class, subjectId));

        mockMvc.perform(delete("/api/knowledge-points/{id}", pointId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/subjects/{id}", subjectId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM subject WHERE id = ?", Integer.class, subjectId));
    }

    @Test
    void protectedEndpointsShouldRejectMissingToken() throws Exception {
        mockMvc.perform(get("/api/subjects"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(get("/api/subjects/options"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(get("/api/subjects/1"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/subjects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectCode":"MATH","subjectName":"数学","educationStage":"JUNIOR",
                                 "gradeMin":7,"gradeMax":9}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/subjects/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":0}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/subjects/1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tenantShouldNotReadUpdateOrDeleteAnotherTenantsSubject() throws Exception {
        long tenantBId = createSecondTenantAccount();
        String tokenA = demoAdminToken();
        String tokenB = login("tenant-b", "admin_b", "TenantB@123456");

        long subjectAId = createSubject(tokenA, "MATH", "A 租户数学", "JUNIOR", 7, 9);

        // 租户 B 看不到租户 A 的科目
        mockMvc.perform(get("/api/subjects").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.records", hasSize(0)));
        mockMvc.perform(get("/api/subjects/options").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));

        // 即使猜测到 ID，跨租户读取/修改/启停/删除均返回 404
        mockMvc.perform(get("/api/subjects/{id}", subjectAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));
        mockMvc.perform(put("/api/subjects/{id}", subjectAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectCode":"HACK","subjectName":"越权修改","educationStage":"JUNIOR",
                                 "gradeMin":7,"gradeMax":9}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));
        mockMvc.perform(patch("/api/subjects/{id}/status", subjectAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":0}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));
        mockMvc.perform(delete("/api/subjects/{id}", subjectAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));

        // 同一科目编码在不同租户内可以重复；tenant_id 由令牌上下文决定
        long subjectBId = createSubject(tokenB, "MATH", "B 租户数学", "JUNIOR", 7, 9);
        Map<String, Object> rowB = jdbcTemplate.queryForMap(
                "SELECT tenant_id, deleted, subject_name FROM subject WHERE id = ?", subjectBId);
        assertEquals(tenantBId, ((Number) rowB.get("tenant_id")).longValue());
        assertEquals(0, ((Number) rowB.get("deleted")).intValue());
        assertEquals("B 租户数学", rowB.get("subject_name"));

        // 客户端伪造 tenantId 参数或请求头不会改变数据范围
        mockMvc.perform(get("/api/subjects")
                        .param("tenantId", "1")
                        .header("X-Tenant-Id", "1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(subjectBId))
                .andExpect(jsonPath("$.data.records[0].tenantId").value(tenantBId));

        // 租户 A 的数据保持完好，且无法访问租户 B 的科目
        mockMvc.perform(get("/api/subjects").header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(subjectAId))
                .andExpect(jsonPath("$.data.records[0].subjectName").value("A 租户数学"));
        mockMvc.perform(get("/api/subjects/{id}", subjectBId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/subjects/{id}", subjectBId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isNotFound());

        Map<String, Object> rowA = jdbcTemplate.queryForMap(
                "SELECT tenant_id, subject_name, description FROM subject WHERE id = ?", subjectAId);
        assertEquals(1L, ((Number) rowA.get("tenant_id")).longValue());
        assertEquals("A 租户数学", rowA.get("subject_name"));
        assertNull(rowA.get("description"));
    }
}
