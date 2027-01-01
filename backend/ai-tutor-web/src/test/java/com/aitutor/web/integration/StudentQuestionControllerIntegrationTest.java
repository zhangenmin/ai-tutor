package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 学生端题库接口集成测试：仅已发布可见、响应脱敏、筛选分页、当前发布版本切换与角色权限。
 */
@Transactional
class StudentQuestionControllerIntegrationTest extends AbstractQuestionIntegrationTest {

    @Test
    void studentShouldOnlyReadPublishedQuestionsAndResponseShouldBeSanitized() throws Exception {
        String adminToken = demoAdminToken();
        long subjectId = createSubject(adminToken, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(adminToken, subjectId, null, "KP-1", "有理数", 7, 9);

        long publishedId = createQuestion(adminToken,
                singleChoicePayload(subjectId, "Q-PUBLISHED", List.of(pointId), "已发布题目：有理数"));
        publish(adminToken, publishedId);

        long draftId = createQuestion(adminToken,
                singleChoicePayload(subjectId, "Q-DRAFT", List.of(pointId), "草稿题目"));
        long archivedId = createQuestion(adminToken,
                trueFalsePayload(subjectId, "Q-ARCHIVED", List.of(pointId), "归档题目"));
        publish(adminToken, archivedId);
        archive(adminToken, archivedId);
        long deletedId = createQuestion(adminToken,
                singleChoicePayload(subjectId, "Q-DELETED", List.of(pointId), "已删除题目"));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/questions/{id}", deletedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk());

        // 第二租户已发布题目
        createSecondTenantAccount();
        String tokenB = login("tenant-b", "admin_b", "TenantB@123456");
        long subjectB = createSubject(tokenB, "MATH-B", "B 数学", "JUNIOR", 7, 9);
        long pointB = createPoint(tokenB, subjectB, null, "KP-B", "B 知识点", 7, 9);
        long questionB = createQuestion(tokenB,
                singleChoicePayload(subjectB, "Q-B", List.of(pointB), "B 租户已发布题目"));
        publish(tokenB, questionB);

        String studentToken = createDemoUserToken("stu_read", "STUDENT");

        // 列表仅返回当前租户已发布题目
        mockMvc.perform(get("/api/student/questions")
                        .param("size", "100")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records", hasSize(1)))
                .andExpect(jsonPath("$.data.records[0].id").value(publishedId))
                .andExpect(jsonPath("$.data.records[0].versionNo").value(1))
                .andExpect(jsonPath("$.data.records[0].answer").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].answerData").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].referenceAnswer").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].explanation").doesNotExist());

        // 详情脱敏断言：字段 + 原始响应文本
        MvcResult detailResult = mockMvc.perform(get("/api/student/questions/{id}", publishedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(publishedId))
                .andExpect(jsonPath("$.data.questionCode").value("Q-PUBLISHED"))
                .andExpect(jsonPath("$.data.questionType").value("SINGLE_CHOICE"))
                .andExpect(jsonPath("$.data.stem").value("已发布题目：有理数"))
                .andExpect(jsonPath("$.data.difficulty").value(2))
                .andExpect(jsonPath("$.data.gradeMin").value(7))
                .andExpect(jsonPath("$.data.gradeMax").value(8))
                .andExpect(jsonPath("$.data.subjectId").value(subjectId))
                .andExpect(jsonPath("$.data.subjectName").value("数学"))
                .andExpect(jsonPath("$.data.knowledgePoints", hasSize(1)))
                .andExpect(jsonPath("$.data.knowledgePoints[0].pointCode").value("KP-1"))
                .andExpect(jsonPath("$.data.options", hasSize(4)))
                .andExpect(jsonPath("$.data.options[0].optionKey").value("D"))
                .andExpect(jsonPath("$.data.options[0].optionContent").value("√3"))
                .andExpect(jsonPath("$.data.options[0].sortOrder").value(10))
                .andExpect(jsonPath("$.data.options[0].isCorrect").doesNotExist())
                .andExpect(jsonPath("$.data.versionNo").value(1))
                .andExpect(jsonPath("$.data.answer").doesNotExist())
                .andExpect(jsonPath("$.data.answerData").doesNotExist())
                .andExpect(jsonPath("$.data.referenceAnswer").doesNotExist())
                .andExpect(jsonPath("$.data.explanation").doesNotExist())
                .andExpect(jsonPath("$.data.scoringRubric").doesNotExist())
                .andExpect(jsonPath("$.data.correctOptionKeys").doesNotExist())
                .andExpect(jsonPath("$.data.isCorrect").doesNotExist())
                .andReturn();
        String rawBody = detailResult.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertFalse(rawBody.contains("answerData"));
        assertFalse(rawBody.contains("referenceAnswer"));
        assertFalse(rawBody.contains("explanation"));
        assertFalse(rawBody.contains("scoringRubric"));
        assertFalse(rawBody.contains("correctOptionKeys"));
        assertFalse(rawBody.contains("isCorrect"));
        assertFalse(rawBody.contains("1/2 可以写成分数形式"));

        // 草稿、归档、已删除、跨租户题目均统一 404
        mockMvc.perform(get("/api/student/questions/{id}", draftId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("题目不存在"));
        mockMvc.perform(get("/api/student/questions/{id}", archivedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/student/questions/{id}", deletedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/student/questions/{id}", questionB)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/student/questions/{id}", 999999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isNotFound());

        // 学生列表看不到其他租户、草稿、归档、已删除
        mockMvc.perform(get("/api/student/questions").param("keyword", "B 租户")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/student/questions").param("keyword", "草稿")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/student/questions").param("keyword", "归档")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void studentListShouldFilterAndFollowCurrentPublishedVersion() throws Exception {
        String adminToken = demoAdminToken();
        long mathId = createSubject(adminToken, "MATH", "数学", "JUNIOR", 7, 9);
        long physicsId = createSubject(adminToken, "PHY", "物理", "JUNIOR", 7, 9);
        long mathPoint1 = createPoint(adminToken, mathId, null, "MATH-KP1", "有理数", 7, 9);
        long mathPoint2 = createPoint(adminToken, mathId, null, "MATH-KP2", "偶数", 7, 9);
        long physicsPoint = createPoint(adminToken, physicsId, null, "PHY-KP1", "矢量", 7, 9);

        Map<String, Object> q1 = singleChoicePayload(
                mathId, "Q-MATH-1", List.of(mathPoint1), "有理数的概念");
        q1.put("difficulty", 1);
        q1.put("gradeMin", 7);
        q1.put("gradeMax", 7);
        long q1Id = createQuestion(adminToken, q1);

        Map<String, Object> q2 = multipleChoicePayload(
                mathId, "Q-MATH-2", List.of(mathPoint2), "偶数的性质");
        q2.put("difficulty", 3);
        q2.put("gradeMin", 7);
        q2.put("gradeMax", 8);
        long q2Id = createQuestion(adminToken, q2);

        Map<String, Object> q3 = trueFalsePayload(
                physicsId, "Q-PHY-1", List.of(physicsPoint), "力是矢量");
        q3.put("difficulty", 2);
        q3.put("gradeMin", 8);
        q3.put("gradeMax", 9);
        long q3Id = createQuestion(adminToken, q3);

        // 草稿题目不出现在学生列表
        long draftId = createQuestion(adminToken,
                fillBlankPayload(mathId, "Q-DRAFT", List.of(mathPoint1), "草稿填空题"));
        assertTrue(draftId > 0);

        publish(adminToken, q1Id);
        publish(adminToken, q2Id);
        publish(adminToken, q3Id);

        String studentToken = createDemoUserToken("stu_filter", "STUDENT");

        mockMvc.perform(get("/api/student/questions")
                        .param("size", "100")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.records", hasSize(3)));

        mockMvc.perform(get("/api/student/questions").param("subjectId", String.valueOf(mathId))
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(get("/api/student/questions").param("questionType", "MULTIPLE_CHOICE")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q2Id));
        mockMvc.perform(get("/api/student/questions").param("difficulty", "3")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q2Id));
        mockMvc.perform(get("/api/student/questions").param("grade", "8")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(get("/api/student/questions").param("knowledgePointId", String.valueOf(mathPoint1))
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q1Id));
        mockMvc.perform(get("/api/student/questions").param("keyword", "矢量")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q3Id));
        mockMvc.perform(get("/api/student/questions").param("keyword", "Q-MATH-2")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q2Id));

        // 分页
        mockMvc.perform(get("/api/student/questions")
                        .param("page", "1").param("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.records", hasSize(2)));
        mockMvc.perform(get("/api/student/questions")
                        .param("page", "2").param("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records", hasSize(1)));

        // 查询参数校验
        mockMvc.perform(get("/api/student/questions").param("questionType", "BAD")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/student/questions").param("difficulty", "0")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/student/questions").param("grade", "13")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isBadRequest());

        // 编辑已发布题目生成草稿：学生仍看到旧发布版本
        Map<String, Object> q1Update = singleChoicePayload(
                mathId, "Q-MATH-1", List.of(mathPoint1), "有理数的新题干（草稿）");
        q1Update.put("difficulty", 1);
        q1Update.put("gradeMin", 7);
        q1Update.put("gradeMax", 7);
        q1Update.put("options", new java.util.ArrayList<>(List.of(
                option("A", "新选项 A", 10), option("B", "新选项 B", 20))));
        q1Update.put("answer", answer(
                new LinkedHashMap<>(Map.of("correctOptionKeys", List.of("A"))),
                null, "新解析", null));
        mockMvc.perform(put("/api/questions/{id}", q1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(q1Update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNo").value(2));

        mockMvc.perform(get("/api/student/questions/{id}", q1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stem").value("有理数的概念"))
                .andExpect(jsonPath("$.data.versionNo").value(1))
                .andExpect(jsonPath("$.data.options", hasSize(4)));

        // 发布 v2 后学生看到新版本
        publish(adminToken, q1Id);
        mockMvc.perform(get("/api/student/questions/{id}", q1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stem").value("有理数的新题干（草稿）"))
                .andExpect(jsonPath("$.data.versionNo").value(2))
                .andExpect(jsonPath("$.data.options", hasSize(2)))
                .andExpect(jsonPath("$.data.answer").doesNotExist());

        // 归档后学生不可见
        archive(adminToken, q1Id);
        mockMvc.perform(get("/api/student/questions/{id}", q1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/student/questions")
                        .param("size", "100")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void studentEndpointsShouldEnforceRolePermissions() throws Exception {
        String adminToken = demoAdminToken();
        long subjectId = createSubject(adminToken, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(adminToken, subjectId, null, "KP-1", "有理数", 7, 9);
        long questionId = createQuestion(adminToken,
                singleChoicePayload(subjectId, "Q-PERM", List.of(pointId), "学生端权限"));
        publish(adminToken, questionId);

        String studentToken = createDemoUserToken("stu_perm", "STUDENT");
        String teacherToken = createDemoUserToken("tea_perm", "TEACHER");
        String parentToken = createDemoUserToken("par_perm", "PARENT");

        // 学生可访问学生端接口
        mockMvc.perform(get("/api/student/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/student/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isOk());

        // 管理员、教师、家长访问学生端接口 403
        mockMvc.perform(get("/api/student/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(get("/api/student/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(teacherToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/student/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parentToken)))
                .andExpect(status().isForbidden());

        // 未登录 401
        mockMvc.perform(get("/api/student/questions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(get("/api/student/questions/{id}", questionId))
                .andExpect(status().isUnauthorized());

        // 学生不能访问教师端接口
        mockMvc.perform(get("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                singleChoicePayload(subjectId, "Q-STU", List.of(pointId), "学生创建"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isForbidden());
    }

    private void publish(String token, long questionId) throws Exception {
        mockMvc.perform(post("/api/questions/{id}/publish", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
    }

    private void archive(String token, long questionId) throws Exception {
        mockMvc.perform(post("/api/questions/{id}/archive", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
    }
}
