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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 知识点接口集成测试：多级树、CRUD、移动、排序、循环防护、删除保护、校验与跨租户隔离。
 */
@Transactional
class KnowledgePointControllerIntegrationTest extends AbstractLearningIntegrationTest {

    private long createPointWithOptions(String token, long subjectId, Long parentId, String code, String name,
                                        int gradeMin, int gradeMax, Integer status, Integer sortOrder) throws Exception {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("subjectId", subjectId);
        payload.put("parentId", parentId);
        payload.put("pointCode", code);
        payload.put("pointName", name);
        payload.put("description", name + "描述");
        payload.put("gradeMin", gradeMin);
        payload.put("gradeMax", gradeMax);
        payload.put("difficulty", 3);
        payload.put("sortOrder", sortOrder);
        payload.put("status", status);
        MvcResult result = mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return readData(result).path("id").asLong();
    }

    @Test
    void treeShouldBuildMultiLevelHierarchyAndPreserveAncestorsWhenFiltering() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);

        long algebraId = createPointWithOptions(token, subjectId, null, "MATH-ALG", "数与代数",
                7, 9, 1, 10);
        long geometryId = createPointWithOptions(token, subjectId, null, "MATH-GEO", "图形与几何",
                8, 9, 0, 20);
        long rationalId = createPointWithOptions(token, subjectId, algebraId, "MATH-ALG-01", "有理数",
                7, 8, 1, 20);
        long equationId = createPointWithOptions(token, subjectId, algebraId, "MATH-ALG-02", "一元一次方程",
                7, 8, 1, 10);
        long numberLineId = createPointWithOptions(token, subjectId, rationalId, "MATH-ALG-01-01", "数轴",
                7, 7, 1, 10);

        // 全量树：根节点按 sortOrder 排序；子节点按 sortOrder、id 排序；支持多级嵌套
        MvcResult treeResult = mockMvc.perform(get("/api/knowledge-points/tree")
                        .param("subjectId", String.valueOf(subjectId))
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].id").value(algebraId))
                .andExpect(jsonPath("$.data[0].pointName").value("数与代数"))
                .andExpect(jsonPath("$.data[0].children", hasSize(2)))
                .andExpect(jsonPath("$.data[0].children[0].id").value(equationId))
                .andExpect(jsonPath("$.data[0].children[1].id").value(rationalId))
                .andExpect(jsonPath("$.data[0].children[1].children", hasSize(1)))
                .andExpect(jsonPath("$.data[0].children[1].children[0].id").value(numberLineId))
                .andExpect(jsonPath("$.data[0].children[1].children[0].pointName").value("数轴"))
                .andExpect(jsonPath("$.data[1].id").value(geometryId))
                .andReturn();
        JsonNode tree = readData(treeResult);
        assertEquals(algebraId, tree.path(0).path("id").asLong());
        assertEquals(numberLineId, tree.path(0).path("children").path(1).path("children").path(0).path("id").asLong());

        // 按年级筛选：仅保留覆盖该年级的节点及其祖先链路
        mockMvc.perform(get("/api/knowledge-points/tree")
                        .param("subjectId", String.valueOf(subjectId))
                        .param("grade", "7")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(algebraId))
                .andExpect(jsonPath("$.data[0].children", hasSize(2)))
                .andExpect(jsonPath("$.data[0].children[0].id").value(equationId))
                .andExpect(jsonPath("$.data[0].children[1].id").value(rationalId))
                .andExpect(jsonPath("$.data[0].children[1].children", hasSize(1)));

        // 按状态筛选：只返回停用节点
        mockMvc.perform(get("/api/knowledge-points/tree")
                        .param("subjectId", String.valueOf(subjectId))
                        .param("status", "0")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(geometryId));

        // 关键字命中深层子节点时保留祖先链路
        mockMvc.perform(get("/api/knowledge-points/tree")
                        .param("subjectId", String.valueOf(subjectId))
                        .param("keyword", "数轴")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(algebraId))
                .andExpect(jsonPath("$.data[0].children", hasSize(1)))
                .andExpect(jsonPath("$.data[0].children[0].id").value(rationalId))
                .andExpect(jsonPath("$.data[0].children[0].children", hasSize(1)))
                .andExpect(jsonPath("$.data[0].children[0].children[0].id").value(numberLineId));

        // 无匹配时返回空数组；非法参数返回 400
        mockMvc.perform(get("/api/knowledge-points/tree")
                        .param("subjectId", String.valueOf(subjectId))
                        .param("keyword", "不存在的知识点")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));
        mockMvc.perform(get("/api/knowledge-points/tree")
                        .param("subjectId", String.valueOf(subjectId))
                        .param("grade", "13")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/knowledge-points/tree")
                        .param("subjectId", "999999")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));
    }

    @Test
    void crudParentChildrenSortMoveAndCodeReuseShouldWork() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);

        long rootId = createPoint(token, subjectId, null, "KP-ROOT", "根知识点", 7, 9);
        long child1Id = createPoint(token, subjectId, rootId, "KP-C1", "子知识点一", 7, 8);
        long child2Id = createPoint(token, subjectId, rootId, "KP-C2", "子知识点二", 8, 9);

        // 详情与自动排序：新建子节点自动排在已有兄弟之后
        mockMvc.perform(get("/api/knowledge-points/{id}", child1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.parentId").value(rootId))
                .andExpect(jsonPath("$.data.subjectId").value(subjectId))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.difficulty").value(2))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.sortOrder").value(10));
        mockMvc.perform(get("/api/knowledge-points/{id}", child2Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sortOrder").value(20));

        // 父级 / 子级查询
        mockMvc.perform(get("/api/knowledge-points/{id}/parent", child1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(rootId))
                .andExpect(jsonPath("$.data.pointName").value("根知识点"));
        mockMvc.perform(get("/api/knowledge-points/{id}/parent", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").doesNotExist());
        mockMvc.perform(get("/api/knowledge-points/{id}/children", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].id").value(child1Id))
                .andExpect(jsonPath("$.data[1].id").value(child2Id));

        // 更新：清空描述、更新难度/排序，父节点保持不变；status 为空保持原值
        mockMvc.perform(put("/api/knowledge-points/{id}", child1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pointCode":"KP-C1","pointName":"子知识点一（更新）","description":" ",
                                 "gradeMin":7,"gradeMax":8,"difficulty":4,"sortOrder":50}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pointName").value("子知识点一（更新）"))
                .andExpect(jsonPath("$.data.description").doesNotExist())
                .andExpect(jsonPath("$.data.difficulty").value(4))
                .andExpect(jsonPath("$.data.sortOrder").value(50))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.parentId").value(rootId));

        // 排序接口：调整后 children 按新的 sortOrder 排列
        mockMvc.perform(patch("/api/knowledge-points/{id}/sort", child1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sortOrder":5}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sortOrder").value(5));
        mockMvc.perform(get("/api/knowledge-points/{id}/children", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(child1Id))
                .andExpect(jsonPath("$.data[1].id").value(child2Id));

        // 移动：child1 移动到 child2 下
        mockMvc.perform(patch("/api/knowledge-points/{id}/move", child1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", child2Id))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.parentId").value(child2Id));
        mockMvc.perform(get("/api/knowledge-points/{id}/parent", child1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(child2Id));
        mockMvc.perform(get("/api/knowledge-points/{id}/children", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(child2Id));

        // 移动回根级（parentId = null），排序值自动排到根级最后
        mockMvc.perform(patch("/api/knowledge-points/{id}/move", child1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":null}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.parentId").doesNotExist())
                .andExpect(jsonPath("$.data.sortOrder").value(20));
        assertEquals(null, jdbcTemplate.queryForObject(
                "SELECT parent_id FROM knowledge_point WHERE id = ?", Long.class, child1Id));

        // 删除子节点后，编码可复用
        mockMvc.perform(delete("/api/knowledge-points/{id}", child1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/knowledge-points/{id}", child1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("知识点不存在"));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM knowledge_point WHERE id = ?", Integer.class, child1Id));
        long reusedId = createPoint(token, subjectId, null, "KP-C1", "复用编码", 7, 8);
        assertTrue(reusedId != child1Id);

        // 排序值负数校验
        mockMvc.perform(patch("/api/knowledge-points/{id}/sort", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sortOrder":-1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void shouldRejectCyclicMoveAndCrossSubjectParent() throws Exception {
        String token = demoAdminToken();
        long mathId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long chineseId = createSubject(token, "CHN", "语文", "JUNIOR", 7, 9);

        long rootId = createPoint(token, mathId, null, "MATH-R", "根节点", 7, 9);
        long childId = createPoint(token, mathId, rootId, "MATH-C", "子节点", 7, 9);
        long grandchildId = createPoint(token, mathId, childId, "MATH-G", "孙节点", 7, 9);
        long otherSubjectPointId = createPoint(token, chineseId, null, "CHN-R", "语文根节点", 7, 9);

        // 移动到自身
        mockMvc.perform(patch("/api/knowledge-points/{id}/move", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", rootId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("不能将知识点移动到自身或其子节点下"));

        // 移动到直接子节点
        mockMvc.perform(patch("/api/knowledge-points/{id}/move", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", childId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("不能将知识点移动到自身或其子节点下"));

        // 移动到多级子孙节点
        mockMvc.perform(patch("/api/knowledge-points/{id}/move", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", grandchildId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("不能将知识点移动到自身或其子节点下"));

        // 移动后父子关系保持原样
        assertEquals(null, jdbcTemplate.queryForObject(
                "SELECT parent_id FROM knowledge_point WHERE id = ?", Long.class, rootId));
        assertEquals(rootId, jdbcTemplate.queryForObject(
                "SELECT parent_id FROM knowledge_point WHERE id = ?", Long.class, childId));

        // 合法移动：孙节点移动回根级后再移回 child 下
        mockMvc.perform(patch("/api/knowledge-points/{id}/move", grandchildId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":null}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/knowledge-points/{id}/move", grandchildId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", childId))))
                .andExpect(status().isOk());

        // 不能挂到不存在或跨科目的父节点下
        mockMvc.perform(patch("/api/knowledge-points/{id}/move", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":999999}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("目标父知识点不存在"));
        mockMvc.perform(patch("/api/knowledge-points/{id}/move", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("parentId", otherSubjectPointId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("目标父知识点不属于当前科目"));

        // 新增时父节点必须存在且属于同一科目
        mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":%d,"parentId":999999,"pointCode":"MATH-X1","pointName":"孤儿节点",
                                 "gradeMin":7,"gradeMax":9}
                                """.formatted(mathId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("父知识点不存在"));
        mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":%d,"parentId":%d,"pointCode":"MATH-X2","pointName":"跨科目父节点",
                                 "gradeMin":7,"gradeMax":9}
                                """.formatted(mathId, otherSubjectPointId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("父知识点不属于当前科目"));
    }

    @Test
    void deleteShouldBeProtectedWhenKnowledgePointHasChildren() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long rootId = createPoint(token, subjectId, null, "KP-R", "根节点", 7, 9);
        long childId = createPoint(token, subjectId, rootId, "KP-C", "子节点", 7, 9);
        long grandchildId = createPoint(token, subjectId, childId, "KP-G", "孙节点", 7, 8);

        mockMvc.perform(delete("/api/knowledge-points/{id}", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("该知识点下存在子知识点，无法删除"));
        mockMvc.perform(delete("/api/knowledge-points/{id}", childId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("该知识点下存在子知识点，无法删除"));

        // 父节点与子节点均未被删除
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT deleted FROM knowledge_point WHERE id = ?", Integer.class, rootId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT deleted FROM knowledge_point WHERE id = ?", Integer.class, childId));

        // 自底向上删除成功
        mockMvc.perform(delete("/api/knowledge-points/{id}", grandchildId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/knowledge-points/{id}", childId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/knowledge-points/{id}", rootId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        // 逻辑删除后子节点不再出现在树中
        mockMvc.perform(get("/api/knowledge-points/tree")
                        .param("subjectId", String.valueOf(subjectId))
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void createAndUpdateShouldValidateFieldsAndDuplicateCode() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(token, subjectId, null, "KP-1", "有理数", 7, 8);

        // 必填字段校验
        mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":null,"pointCode":" ","pointName":"","gradeMin":null,"gradeMax":null}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", allOf(
                        containsString("subjectId: 所属科目不能为空"),
                        containsString("pointCode: 知识点编码不能为空"),
                        containsString("pointName: 知识点名称不能为空"),
                        containsString("gradeMin: 最低年级不能为空"),
                        containsString("gradeMax: 最高年级不能为空"))));

        // 取值范围校验
        mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":%d,"pointCode":"BAD!","pointName":"非法字段","gradeMin":1,"gradeMax":13,
                                 "difficulty":6,"sortOrder":-1,"status":2}
                                """.formatted(subjectId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", allOf(
                        containsString("pointCode: 知识点编码只能包含字母、数字、下划线、短横线和点"),
                        containsString("gradeMax: 最高年级取值只能为 1-12"),
                        containsString("difficulty: 难度取值只能为 1-5"),
                        containsString("sortOrder: 排序值不能小于 0"),
                        containsString("status: 状态取值只能为 0/1"))));

        // 年级倒挂
        mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":%d,"pointCode":"KP-BAD-1","pointName":"倒挂","gradeMin":9,"gradeMax":7}
                                """.formatted(subjectId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("最低年级不能大于最高年级"));

        // 超出所属科目年级范围
        mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":%d,"pointCode":"KP-BAD-2","pointName":"超出范围","gradeMin":7,"gradeMax":12}
                                """.formatted(subjectId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("知识点年级范围必须在所属科目范围内（7-9）"));

        // 重复编码
        mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":%d,"pointCode":"KP-1","pointName":"重复编码","gradeMin":7,"gradeMax":8}
                                """.formatted(subjectId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("知识点编码已存在：KP-1"));

        // 更新时编码与其他知识点冲突
        long secondId = createPoint(token, subjectId, null, "KP-2", "实数", 8, 9);
        mockMvc.perform(put("/api/knowledge-points/{id}", secondId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pointCode":"KP-1","pointName":"实数","gradeMin":8,"gradeMax":9}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("知识点编码已存在：KP-1"));

        // 不存在的科目 / 知识点
        mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":999999,"pointCode":"KP-NO","pointName":"无科目","gradeMin":7,"gradeMax":8}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));
        mockMvc.perform(put("/api/knowledge-points/{id}", 999999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pointCode":"KP-1","pointName":"不存在","gradeMin":7,"gradeMax":8}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("知识点不存在"));
        assertTrue(pointId > 0);
    }

    @Test
    void protectedEndpointsShouldRejectMissingToken() throws Exception {
        mockMvc.perform(get("/api/knowledge-points/tree").param("subjectId", "1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(get("/api/knowledge-points/1"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/knowledge-points/1/parent"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/knowledge-points/1/children"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/knowledge-points")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":1,"pointCode":"KP-1","pointName":"未认证","gradeMin":7,"gradeMax":8}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/knowledge-points/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pointCode":"KP-1","pointName":"未认证","gradeMin":7,"gradeMax":8}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/knowledge-points/1/sort")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sortOrder":1}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/knowledge-points/1/move")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":null}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/knowledge-points/1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tenantShouldNotAccessAnotherTenantsKnowledgePointsOrCrossLinkSubject() throws Exception {
        long tenantBId = createSecondTenantAccount();
        String tokenA = demoAdminToken();
        String tokenB = login("tenant-b", "admin_b", "TenantB@123456");

        long subjectAId = createSubject(tokenA, "MATH", "A 租户数学", "JUNIOR", 7, 9);
        long pointAId = createPoint(tokenA, subjectAId, null, "A-KP-1", "A 租户知识点", 7, 9);

        // 租户 B 无法查询租户 A 科目的知识点树
        mockMvc.perform(get("/api/knowledge-points/tree").param("subjectId", String.valueOf(subjectAId))
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));

        // 租户 B 无法读取/修改/排序/移动/删除租户 A 的知识点
        mockMvc.perform(get("/api/knowledge-points/{id}", pointAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("知识点不存在"));
        mockMvc.perform(get("/api/knowledge-points/{id}/parent", pointAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/knowledge-points/{id}/children", pointAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/knowledge-points/{id}", pointAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pointCode":"HACK","pointName":"越权修改","gradeMin":7,"gradeMax":9}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/knowledge-points/{id}/sort", pointAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sortOrder":99}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/knowledge-points/{id}/move", pointAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId":null}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/knowledge-points/{id}", pointAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());

        // 租户 B 不能把自己的知识点关联到租户 A 的科目
        mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":%d,"pointCode":"B-HACK","pointName":"跨租户科目",
                                 "gradeMin":7,"gradeMax":9}
                                """.formatted(subjectAId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("科目不存在"));

        // 租户 B 不能把自己的知识点挂到租户 A 的父节点下
        long subjectBId = createSubject(tokenB, "MATH", "B 租户数学", "JUNIOR", 7, 9);
        mockMvc.perform(post("/api/knowledge-points")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectId":%d,"parentId":%d,"pointCode":"B-HACK-P","pointName":"跨租户父节点",
                                 "gradeMin":7,"gradeMax":9}
                                """.formatted(subjectBId, pointAId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("父知识点不存在"));

        // 数据库中不存在任何跨租户关联记录
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM knowledge_point WHERE tenant_id = ? AND subject_id = ?",
                Integer.class, tenantBId, subjectAId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM knowledge_point WHERE tenant_id = ? AND parent_id = ?",
                Integer.class, tenantBId, pointAId));

        // 租户 B 正常创建自己的知识点；租户 A 无法访问
        long pointBId = createPoint(tokenB, subjectBId, null, "B-KP-1", "B 租户知识点", 7, 9);
        mockMvc.perform(get("/api/knowledge-points/tree").param("subjectId", String.valueOf(subjectBId))
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(pointBId))
                .andExpect(jsonPath("$.data[0].tenantId").value(tenantBId));
        mockMvc.perform(get("/api/knowledge-points/{id}", pointBId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/knowledge-points/{id}", pointBId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/knowledge-points/tree").param("subjectId", String.valueOf(subjectAId))
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(pointAId));

        Map<String, Object> rowA = jdbcTemplate.queryForMap(
                "SELECT tenant_id, subject_id, parent_id, deleted FROM knowledge_point WHERE id = ?", pointAId);
        assertEquals(1L, ((Number) rowA.get("tenant_id")).longValue());
        assertEquals(subjectAId, ((Number) rowA.get("subject_id")).longValue());
        assertEquals(0, ((Number) rowA.get("deleted")).intValue());
    }
}
