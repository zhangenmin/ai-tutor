package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 教师端题库接口集成测试：五种题型、校验、知识点多对多、版本与发布、筛选分页、删除保护、租户隔离与角色权限。
 */
@Transactional
class QuestionControllerIntegrationTest extends AbstractQuestionIntegrationTest {

    @Test
    void createShouldSupportAllFiveQuestionTypesAndPersistAnswerAndKnowledgePoints() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long point1 = createPoint(token, subjectId, null, "KP-1", "有理数", 7, 8);
        long point2 = createPoint(token, subjectId, null, "KP-2", "实数", 8, 9);

        MvcResult singleResult = mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                singleChoicePayload(subjectId, "Q-SINGLE", List.of(point1, point2), "下列各数中，属于有理数的是（ ）"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.tenantId").value(1))
                .andExpect(jsonPath("$.data.subjectId").value(subjectId))
                .andExpect(jsonPath("$.data.subjectName").value("数学"))
                .andExpect(jsonPath("$.data.questionCode").value("Q-SINGLE"))
                .andExpect(jsonPath("$.data.questionType").value("SINGLE_CHOICE"))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.versionNo").value(1))
                .andExpect(jsonPath("$.data.versionStatus").value("DRAFT"))
                .andExpect(jsonPath("$.data.latestVersionNo").value(1))
                .andExpect(jsonPath("$.data.hasDraft").value(true))
                .andExpect(jsonPath("$.data.options", hasSize(4)))
                .andExpect(jsonPath("$.data.options[0].optionKey").value("D"))
                .andExpect(jsonPath("$.data.options[1].optionKey").value("C"))
                .andExpect(jsonPath("$.data.options[3].optionKey").value("A"))
                .andExpect(jsonPath("$.data.knowledgePointIds", hasSize(2)))
                .andExpect(jsonPath("$.data.knowledgePoints", hasSize(2)))
                .andExpect(jsonPath("$.data.knowledgePoints[0].pointCode").value("KP-1"))
                .andExpect(jsonPath("$.data.answer.answerData.correctOptionKeys", hasSize(1)))
                .andExpect(jsonPath("$.data.answer.answerData.correctOptionKeys[0]").value("C"))
                .andExpect(jsonPath("$.data.answer.referenceAnswer").value("C"))
                .andExpect(jsonPath("$.data.answer.explanation").value("1/2 可以写成分数形式，是有理数。"))
                .andExpect(jsonPath("$.data.publishedVersionNo").doesNotExist())
                .andReturn();
        long singleId = readDataOf(singleResult).path("id").asLong();

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT tenant_id, created_by, updated_by, deleted FROM question WHERE id = ?", singleId);
        assertEquals(1L, ((Number) row.get("tenant_id")).longValue());
        assertEquals(1L, ((Number) row.get("created_by")).longValue());
        assertEquals(1L, ((Number) row.get("updated_by")).longValue());
        assertEquals(0, ((Number) row.get("deleted")).intValue());
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM question_knowledge_point WHERE question_id = ? AND deleted = 0",
                Integer.class, singleId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM question_answer WHERE question_id = ? AND deleted = 0",
                Integer.class, singleId));
        assertEquals(4, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM question_option WHERE question_id = ? AND deleted = 0",
                Integer.class, singleId));

        // 多选题
        long multipleId = createQuestion(token,
                multipleChoicePayload(subjectId, "Q-MULTI", List.of(point1), "下列各数中，哪些是偶数？"));
        mockMvc.perform(get("/api/questions/{id}", multipleId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questionType").value("MULTIPLE_CHOICE"))
                .andExpect(jsonPath("$.data.answer.answerData.correctOptionKeys", hasSize(2)))
                .andExpect(jsonPath("$.data.answer.answerData.correctOptionKeys[0]").value("A"))
                .andExpect(jsonPath("$.data.answer.answerData.correctOptionKeys[1]").value("C"))
                .andExpect(jsonPath("$.data.answer.referenceAnswer").value("A、C"));

        // 判断题
        long trueFalseId = createQuestion(token,
                trueFalsePayload(subjectId, "Q-TF", List.of(point1), "1/2 是有理数。"));
        mockMvc.perform(get("/api/questions/{id}", trueFalseId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questionType").value("TRUE_FALSE"))
                .andExpect(jsonPath("$.data.options", hasSize(0)))
                .andExpect(jsonPath("$.data.answer.answerData.value").value(true))
                .andExpect(jsonPath("$.data.answer.referenceAnswer").value("正确"));

        // 填空题
        long fillId = createQuestion(token,
                fillBlankPayload(subjectId, "Q-FILL", List.of(point2), "方程 x² - 2x - 8 = 0 的解为 ____、____。"));
        mockMvc.perform(get("/api/questions/{id}", fillId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questionType").value("FILL_BLANK"))
                .andExpect(jsonPath("$.data.answer.answerData.blanks", hasSize(2)))
                .andExpect(jsonPath("$.data.answer.answerData.blanks[0][1]").value("四"))
                .andExpect(jsonPath("$.data.answer.answerData.blanks[1][0]").value("-2"))
                .andExpect(jsonPath("$.data.answer.referenceAnswer").value("4 / 四；-2"));

        // 解答题
        long shortId = createQuestion(token,
                shortAnswerPayload(subjectId, "Q-SHORT", List.of(point2), "解方程 2x - 4 = 0。"));
        mockMvc.perform(get("/api/questions/{id}", shortId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questionType").value("SHORT_ANSWER"))
                .andExpect(jsonPath("$.data.answer.referenceAnswer").value("x = 2"))
                .andExpect(jsonPath("$.data.answer.answerData.referenceAnswer").value("x = 2"))
                .andExpect(jsonPath("$.data.answer.answerData.scoringPoints", hasSize(2)))
                .andExpect(jsonPath("$.data.answer.scoringRubric").value("步骤完整、结果正确得满分"));

        // 教师端列表包含全部题目且不返回答案/解析
        mockMvc.perform(get("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.records", hasSize(5)))
                .andExpect(jsonPath("$.data.records[0].answer").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].answerData").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].referenceAnswer").doesNotExist());
    }

    @Test
    void createShouldValidateFieldsByQuestionType() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(token, subjectId, null, "KP-1", "有理数", 7, 9);

        Map<String, Object> blankPayload = questionPayload(subjectId, " ", "UNKNOWN", List.of(), " ");
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankPayload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", allOf(
                        containsString("questionCode: 题目编码不能为空"),
                        containsString("questionType: 题型不支持的取值"),
                        containsString("stem: 题干不能为空"),
                        containsString("knowledgePointIds: 知识点不能为空"))));

        Map<String, Object> singleTwoAnswers = singleChoicePayload(
                subjectId, "Q-BAD-1", List.of(pointId), "单选");
        singleTwoAnswers.put("answer", answer(
                new LinkedHashMap<>(Map.of("correctOptionKeys", List.of("A", "B"))),
                null, null, null));
        expectBadRequest(token, singleTwoAnswers,
                "正确答案数量不正确：单选题必须有且仅有 1 个正确选项");

        Map<String, Object> singleMissingKey = singleChoicePayload(
                subjectId, "Q-BAD-2", List.of(pointId), "单选");
        singleMissingKey.put("answer", answer(
                new LinkedHashMap<>(Map.of("correctOptionKeys", List.of("Z"))),
                null, null, null));
        expectBadRequest(token, singleMissingKey, "answer.answerData.correctOptionKeys: 正确选项必须存在于选项中");

        Map<String, Object> multipleOneAnswer = multipleChoicePayload(
                subjectId, "Q-BAD-3", List.of(pointId), "多选");
        multipleOneAnswer.put("answer", answer(
                new LinkedHashMap<>(Map.of("correctOptionKeys", List.of("A"))),
                null, null, null));
        expectBadRequest(token, multipleOneAnswer,
                "正确答案数量不正确：多选题至少需要 2 个正确选项");

        Map<String, Object> duplicateKey = singleChoicePayload(
                subjectId, "Q-BAD-4", List.of(pointId), "重复选项");
        duplicateKey.put("options", new java.util.ArrayList<>(List.of(
                option("A", "选项1", 1), option("A", "选项2", 2))));
        expectBadRequest(token, duplicateKey, "options: 选项 key 不能重复");

        Map<String, Object> invalidKey = singleChoicePayload(
                subjectId, "Q-BAD-5", List.of(pointId), "非法选项 key");
        invalidKey.put("options", new java.util.ArrayList<>(List.of(
                option("a", "选项1", 1), option("B", "选项2", 2))));
        expectBadRequest(token, invalidKey, "options: 选项 key 只能为大写字母 A-Z");

        Map<String, Object> trueFalseWithOptions = trueFalsePayload(
                subjectId, "Q-BAD-6", List.of(pointId), "判断题带选项");
        trueFalseWithOptions.put("options", choiceOptions());
        expectBadRequest(token, trueFalseWithOptions, "options: 当前题型不能设置选项");

        Map<String, Object> trueFalseInvalidValue = trueFalsePayload(
                subjectId, "Q-BAD-7", List.of(pointId), "判断题非法答案");
        trueFalseInvalidValue.put("answer", answer(
                new LinkedHashMap<>(Map.of("value", "true")),
                null, null, null));
        expectBadRequest(token, trueFalseInvalidValue,
                "answer.answerData.value: 判断题答案必须为 true 或 false");

        Map<String, Object> fillEmpty = fillBlankPayload(
                subjectId, "Q-BAD-8", List.of(pointId), "填空");
        fillEmpty.put("answer", answer(
                new LinkedHashMap<>(Map.of("blanks", List.of())),
                null, null, null));
        expectBadRequest(token, fillEmpty, "answer.answerData.blanks: 填空题至少需要一个空");

        Map<String, Object> fillEmptyAccepted = fillBlankPayload(
                subjectId, "Q-BAD-9", List.of(pointId), "填空");
        fillEmptyAccepted.put("answer", answer(
                new LinkedHashMap<>(Map.of("blanks", List.of(List.of(" ")))),
                null, null, null));
        expectBadRequest(token, fillEmptyAccepted,
                "answer.answerData.blanks: 每个空至少提供一个可接受答案");

        Map<String, Object> shortMissingReference = shortAnswerPayload(
                subjectId, "Q-BAD-10", List.of(pointId), "解答");
        shortMissingReference.put("answer", answer(
                new LinkedHashMap<>(Map.of("scoringPoints", List.of("要点"))),
                "  ", null, null));
        expectBadRequest(token, shortMissingReference, "answer.referenceAnswer: 解答题必须填写参考答案");

        Map<String, Object> reversedGrade = singleChoicePayload(
                subjectId, "Q-BAD-11", List.of(pointId), "年级倒挂");
        reversedGrade.put("gradeMin", 9);
        reversedGrade.put("gradeMax", 7);
        expectBadRequest(token, reversedGrade, "最低年级不能大于最高年级");

        Map<String, Object> gradeOutsideSubject = singleChoicePayload(
                subjectId, "Q-BAD-12", List.of(pointId), "年级超范围");
        gradeOutsideSubject.put("gradeMin", 10);
        gradeOutsideSubject.put("gradeMax", 12);
        expectBadRequest(token, gradeOutsideSubject, "题目年级范围必须在所属科目范围内（7-9）");

        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM question WHERE question_code LIKE 'Q-BAD-%'", Integer.class));
    }

    @Test
    void knowledgePointAssociationAndQuestionCodeRulesShouldBeEnforced() throws Exception {
        String token = demoAdminToken();
        long mathId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long physicsId = createSubject(token, "PHY", "物理", "JUNIOR", 7, 9);
        long mathPoint1 = createPoint(token, mathId, null, "MATH-KP1", "有理数", 7, 9);
        long mathPoint2 = createPoint(token, mathId, null, "MATH-KP2", "实数", 7, 9);
        long physicsPoint = createPoint(token, physicsId, null, "PHY-KP1", "力", 7, 9);

        long tenantB = createSecondTenantAccount();
        String tokenB = login("tenant-b", "admin_b", "TenantB@123456");
        long subjectB = createSubject(tokenB, "MATH-B", "B 数学", "JUNIOR", 7, 9);
        long pointB = createPoint(tokenB, subjectB, null, "KP-B", "B 知识点", 7, 9);

        // 重复知识点自动去重，多对多关联
        Map<String, Object> multiPointPayload = singleChoicePayload(
                mathId, "Q-KP", List.of(mathPoint1, mathPoint2, mathPoint1), "多知识点");
        MvcResult result = mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(multiPointPayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.knowledgePointIds", hasSize(2)))
                .andExpect(jsonPath("$.data.knowledgePoints", hasSize(2)))
                .andReturn();
        long questionId = readDataOf(result).path("id").asLong();
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM question_knowledge_point WHERE question_id = ? AND deleted = 0",
                Integer.class, questionId));

        // 知识点不属于题目所属科目
        expectBadRequest(token, singleChoicePayload(
                        mathId, "Q-CROSS-SUBJECT", List.of(physicsPoint), "跨科目知识点"),
                "知识点不属于当前科目");

        // 知识点不存在
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                singleChoicePayload(mathId, "Q-MISSING-KP", List.of(999999L), "不存在知识点"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("知识点不存在"));

        // 跨租户知识点不可用
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                singleChoicePayload(mathId, "Q-CROSS-TENANT-KP", List.of(pointB), "跨租户知识点"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("知识点不存在"));

        // 空知识点
        expectBadRequest(token, singleChoicePayload(mathId, "Q-NO-KP", List.of(), "无知识点"),
                "knowledgePointIds: 知识点不能为空");

        // 编码唯一
        createQuestion(token, singleChoicePayload(mathId, "Q-DUP", List.of(mathPoint1), "编码唯一"));
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                singleChoicePayload(mathId, "Q-DUP", List.of(mathPoint1), "重复编码"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("题目编码已存在：Q-DUP"));

        // 逻辑删除后编码可复用
        long reusableId = createQuestion(token,
                singleChoicePayload(mathId, "Q-REUSE", List.of(mathPoint1), "待删除"));
        mockMvc.perform(delete("/api/questions/{id}", reusableId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        long recreatedId = createQuestion(token,
                singleChoicePayload(mathId, "Q-REUSE", List.of(mathPoint1), "复用编码"));
        assertNotEquals(reusableId, recreatedId);
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM question WHERE question_code = 'Q-REUSE' AND deleted = 0",
                Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM question WHERE question_code = 'Q-REUSE' AND deleted = 1",
                Integer.class));
        // 使用其他租户创建的科目 ID 不可创建题目
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                singleChoicePayload(subjectB, "Q-CROSS-SUBJECT-ID", List.of(pointB), "跨租户科目"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));
        assertTrue(tenantB > 0);
    }

    @Test
    void versionPublishAndArchiveFlowShouldPreservePublishedHistory() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(token, subjectId, null, "KP-1", "有理数", 7, 9);

        long questionId = createQuestion(token,
                singleChoicePayload(subjectId, "Q-FLOW", List.of(pointId), "原始题干"));

        // 发布 v1
        mockMvc.perform(post("/api/questions/{id}/publish", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.versionNo").value(1))
                .andExpect(jsonPath("$.data.versionStatus").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1))
                .andExpect(jsonPath("$.data.hasDraft").value(false))
                .andExpect(jsonPath("$.data.publishedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.answer.answerData.correctOptionKeys[0]").value("C"));

        // 无待发布草稿
        mockMvc.perform(post("/api/questions/{id}/publish", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("当前没有待发布草稿"));

        // 编辑已发布题目 -> 创建 v2 草稿，v1 保持不变
        Map<String, Object> updateV2 = singleChoicePayload(
                subjectId, "Q-FLOW", List.of(pointId), "更新后的题干");
        updateV2.put("difficulty", 4);
        updateV2.put("options", new java.util.ArrayList<>(List.of(
                option("A", "新选项 A", 10), option("B", "新选项 B", 20))));
        updateV2.put("answer", answer(
                new LinkedHashMap<>(Map.of("correctOptionKeys", List.of("A"))),
                null, "新解析", null));
        MvcResult v2Result = mockMvc.perform(put("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateV2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.versionNo").value(2))
                .andExpect(jsonPath("$.data.versionStatus").value("DRAFT"))
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1))
                .andExpect(jsonPath("$.data.latestVersionNo").value(2))
                .andExpect(jsonPath("$.data.hasDraft").value(true))
                .andExpect(jsonPath("$.data.stem").value("更新后的题干"))
                .andExpect(jsonPath("$.data.difficulty").value(4))
                .andExpect(jsonPath("$.data.options", hasSize(2)))
                .andExpect(jsonPath("$.data.answer.answerData.correctOptionKeys[0]").value("A"))
                .andReturn();
        long version2Id = readDataOf(v2Result).path("versionId").asLong();

        // v1 仍为 PUBLISHED 且内容未变
        assertEquals("PUBLISHED", jdbcTemplate.queryForObject(
                "SELECT status FROM question_version WHERE question_id = ? AND version_no = 1",
                String.class, questionId));
        assertEquals("原始题干", jdbcTemplate.queryForObject(
                "SELECT stem FROM question_version WHERE question_id = ? AND version_no = 1",
                String.class, questionId));
        mockMvc.perform(get("/api/questions/{id}/versions/1", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNo").value(1))
                .andExpect(jsonPath("$.data.versionStatus").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.stem").value("原始题干"))
                .andExpect(jsonPath("$.data.options", hasSize(4)))
                .andExpect(jsonPath("$.data.answer.answerData.correctOptionKeys[0]").value("C"));

        // 版本历史倒序，且摘要不包含答案
        mockMvc.perform(get("/api/questions/{id}/versions", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].versionNo").value(2))
                .andExpect(jsonPath("$.data[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.data[1].versionNo").value(1))
                .andExpect(jsonPath("$.data[1].status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data[0].answer").doesNotExist());

        // 草稿可反复原地更新，不新增版本
        Map<String, Object> updateDraftAgain = new LinkedHashMap<>(updateV2);
        updateDraftAgain.put("stem", "更新后的题干（草稿再次修改）");
        MvcResult againResult = mockMvc.perform(put("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDraftAgain)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNo").value(2))
                .andExpect(jsonPath("$.data.versionId").value(version2Id))
                .andReturn();
        assertEquals(version2Id, readDataOf(againResult).path("versionId").asLong());
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM question_version WHERE question_id = ? AND deleted = 0",
                Integer.class, questionId));

        // 发布 v2 -> v1 归档，v2 发布
        mockMvc.perform(post("/api/questions/{id}/publish", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.versionNo").value(2))
                .andExpect(jsonPath("$.data.versionStatus").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.publishedVersionNo").value(2))
                .andExpect(jsonPath("$.data.hasDraft").value(false));
        assertEquals("ARCHIVED", jdbcTemplate.queryForObject(
                "SELECT status FROM question_version WHERE question_id = ? AND version_no = 1",
                String.class, questionId));
        assertEquals("PUBLISHED", jdbcTemplate.queryForObject(
                "SELECT status FROM question_version WHERE question_id = ? AND version_no = 2",
                String.class, questionId));

        // 再次编辑生成 v3 草稿，然后归档：v2 归档，v3 逻辑删除
        Map<String, Object> updateV3 = new LinkedHashMap<>(updateV2);
        updateV3.put("stem", "归档前未发布草稿");
        mockMvc.perform(put("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateV3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNo").value(3))
                .andExpect(jsonPath("$.data.versionStatus").value("DRAFT"));

        mockMvc.perform(post("/api/questions/{id}/archive", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.data.versionNo").value(2))
                .andExpect(jsonPath("$.data.versionStatus").value("ARCHIVED"))
                .andExpect(jsonPath("$.data.hasDraft").value(false))
                .andExpect(jsonPath("$.data.publishedVersionNo").doesNotExist());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM question_version WHERE question_id = ? AND version_no = 3",
                Integer.class, questionId));
        assertEquals("ARCHIVED", jdbcTemplate.queryForObject(
                "SELECT status FROM question_version WHERE question_id = ? AND version_no = 2",
                String.class, questionId));

        mockMvc.perform(get("/api/questions/{id}/versions", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)));

        // 归档后只读
        mockMvc.perform(put("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateV3)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("已归档题目不可编辑"));
        mockMvc.perform(post("/api/questions/{id}/publish", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("已归档题目不可发布"));
        mockMvc.perform(post("/api/questions/{id}/archive", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("已归档题目不可归档"));

        // 草稿题目不能直接归档
        long draftId = createQuestion(token,
                singleChoicePayload(subjectId, "Q-DRAFT-ARCHIVE", List.of(pointId), "草稿归档"));
        mockMvc.perform(post("/api/questions/{id}/archive", draftId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("只有已发布题目可以归档"));
    }

    @Test
    void teacherListShouldFilterAndPaginateWithoutReturningAnswers() throws Exception {
        String token = demoAdminToken();
        long mathId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long physicsId = createSubject(token, "PHY", "物理", "JUNIOR", 7, 9);
        long mathPoint1 = createPoint(token, mathId, null, "MATH-KP1", "有理数", 7, 9);
        long mathPoint2 = createPoint(token, mathId, null, "MATH-KP2", "偶数", 7, 9);
        long physicsPoint = createPoint(token, physicsId, null, "PHY-KP1", "矢量", 7, 9);

        Map<String, Object> q1 = singleChoicePayload(mathId, "Q-MATH-1", List.of(mathPoint1), "有理数的概念");
        q1.put("difficulty", 1);
        q1.put("gradeMin", 7);
        q1.put("gradeMax", 7);
        long q1Id = createQuestion(token, q1);
        mockMvc.perform(post("/api/questions/{id}/publish", q1Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        Map<String, Object> q2 = multipleChoicePayload(mathId, "Q-MATH-2", List.of(mathPoint2), "偶数的性质");
        q2.put("difficulty", 3);
        q2.put("gradeMin", 7);
        q2.put("gradeMax", 8);
        long q2Id = createQuestion(token, q2);

        Map<String, Object> q3 = trueFalsePayload(physicsId, "Q-PHY-1", List.of(physicsPoint), "力是矢量");
        q3.put("difficulty", 2);
        q3.put("gradeMin", 8);
        q3.put("gradeMax", 9);
        long q3Id = createQuestion(token, q3);

        Map<String, Object> q4 = fillBlankPayload(mathId, "Q-MATH-3", List.of(mathPoint1), "有理数填空");
        q4.put("difficulty", 4);
        q4.put("gradeMin", 7);
        q4.put("gradeMax", 7);
        long q4Id = createQuestion(token, q4);
        mockMvc.perform(post("/api/questions/{id}/publish", q4Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/questions/{id}/archive", q4Id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/questions").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.records", hasSize(4)))
                .andExpect(jsonPath("$.data.records[0].answer").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].referenceAnswer").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].answerData").doesNotExist());

        // 关键字匹配题干
        mockMvc.perform(get("/api/questions").param("keyword", "有理数")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.records[0].questionCode",
                        org.hamcrest.Matchers.anyOf(
                                org.hamcrest.Matchers.is("Q-MATH-1"),
                                org.hamcrest.Matchers.is("Q-MATH-3"))))
                .andExpect(jsonPath("$.data.records[1].questionCode",
                        org.hamcrest.Matchers.anyOf(
                                org.hamcrest.Matchers.is("Q-MATH-1"),
                                org.hamcrest.Matchers.is("Q-MATH-3"))));

        // 关键字匹配编码
        mockMvc.perform(get("/api/questions").param("keyword", "Q-PHY")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q3Id));

        mockMvc.perform(get("/api/questions").param("subjectId", String.valueOf(mathId))
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3));
        mockMvc.perform(get("/api/questions").param("questionType", "TRUE_FALSE")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q3Id));
        mockMvc.perform(get("/api/questions").param("difficulty", "3")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q2Id));
        mockMvc.perform(get("/api/questions").param("grade", "8")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(get("/api/questions").param("knowledgePointId", String.valueOf(mathPoint1))
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(get("/api/questions").param("status", "PUBLISHED")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q1Id));
        mockMvc.perform(get("/api/questions").param("status", "ARCHIVED")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q4Id));
        mockMvc.perform(get("/api/questions").param("subjectId", String.valueOf(mathId))
                        .param("status", "DRAFT")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(q2Id));

        // 分页
        MvcResult page1 = mockMvc.perform(get("/api/questions")
                        .param("page", "1").param("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.records", hasSize(2)))
                .andReturn();
        MvcResult page2 = mockMvc.perform(get("/api/questions")
                        .param("page", "2").param("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records", hasSize(2)))
                .andReturn();
        List<Long> page1Ids = List.of(
                readDataOf(page1).path("records").get(0).path("id").asLong(),
                readDataOf(page1).path("records").get(1).path("id").asLong());
        List<Long> page2Ids = List.of(
                readDataOf(page2).path("records").get(0).path("id").asLong(),
                readDataOf(page2).path("records").get(1).path("id").asLong());
        assertTrue(page1Ids.stream().noneMatch(page2Ids::contains));

        // 查询参数校验
        mockMvc.perform(get("/api/questions").param("questionType", "BAD")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/questions").param("difficulty", "6")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/questions").param("grade", "13")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/questions").param("status", "BAD")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest());

        assertEquals(q1Id + q2Id + q3Id + q4Id,
                List.of(q1Id, q2Id, q3Id, q4Id).stream().mapToLong(Long::longValue).sum());
    }

    @Test
    void deleteShouldLogicallyRemoveAggregateAndReleaseKnowledgePoint() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(token, subjectId, null, "KP-DEL", "删除保护", 7, 9);
        long questionId = createQuestion(token,
                singleChoicePayload(subjectId, "Q-DELETE", List.of(pointId), "删除级联"));

        mockMvc.perform(delete("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("题目不存在"));
        mockMvc.perform(get("/api/questions/{id}/versions", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("题目不存在"));
        mockMvc.perform(delete("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound());

        // 题目、版本、选项、答案、知识点关联均逻辑删除，数据行仍保留
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM question WHERE id = ?", Integer.class, questionId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM question_version WHERE question_id = ?", Integer.class, questionId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM question_option WHERE question_id = ? LIMIT 1", Integer.class, questionId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM question_answer WHERE question_id = ?", Integer.class, questionId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM question_knowledge_point WHERE question_id = ?", Integer.class, questionId));

        // 题目删除后，知识点删除保护解除
        mockMvc.perform(delete("/api/knowledge-points/{id}", pointId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM knowledge_point WHERE id = ?", Integer.class, pointId));
    }

    @Test
    void tenantIsolationShouldBeEnforcedOnAllTeacherEndpoints() throws Exception {
        String tokenA = demoAdminToken();
        long subjectA = createSubject(tokenA, "MATH-A", "A 数学", "JUNIOR", 7, 9);
        long pointA = createPoint(tokenA, subjectA, null, "KP-A", "A 知识点", 7, 9);
        long questionA = createQuestion(tokenA,
                singleChoicePayload(subjectA, "Q-A", List.of(pointA), "A 租户题目"));

        long tenantB = createSecondTenantAccount();
        String tokenB = login("tenant-b", "admin_b", "TenantB@123456");
        long subjectB = createSubject(tokenB, "MATH-B", "B 数学", "JUNIOR", 7, 9);
        long pointB = createPoint(tokenB, subjectB, null, "KP-B", "B 知识点", 7, 9);

        mockMvc.perform(get("/api/questions").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(get("/api/questions/{id}", questionA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("题目不存在"));

        Map<String, Object> updateBody = singleChoicePayload(
                subjectA, "Q-A", List.of(pointA), "B 尝试修改");
        mockMvc.perform(put("/api/questions/{id}", questionA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateBody)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("题目不存在"));
        mockMvc.perform(post("/api/questions/{id}/publish", questionA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/questions/{id}/archive", questionA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/questions/{id}", questionA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/questions/{id}/versions", questionA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/questions/{id}/versions/1", questionA)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());

        // 不能使用其他租户的科目或知识点
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                singleChoicePayload(subjectA, "Q-B-CROSS-SUBJECT", List.of(pointA), "跨租户科目"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                singleChoicePayload(subjectB, "Q-B-CROSS-KP", List.of(pointA), "跨租户知识点"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("知识点不存在"));

        // 客户端伪造 tenantId 与 X-Tenant-Id 不改变数据归属
        Map<String, Object> payloadA = singleChoicePayload(subjectA, "Q-A-FAKE", List.of(pointA), "A 租户伪造请求");
        payloadA.put("tenantId", tenantB);
        long questionA2 = readDataOf(mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                        .header("X-Tenant-Id", String.valueOf(tenantB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payloadA)))
                .andExpect(status().isOk())
                .andReturn()).path("id").asLong();
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT tenant_id FROM question WHERE id = ?", Long.class, questionA2));

        mockMvc.perform(get("/api/questions").header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(get("/api/questions").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void teacherEndpointsShouldEnforceRolePermissions() throws Exception {
        String adminToken = demoAdminToken();
        long subjectId = createSubject(adminToken, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(adminToken, subjectId, null, "KP-PERM", "权限", 7, 9);
        long questionId = createQuestion(adminToken,
                singleChoicePayload(subjectId, "Q-PERM", List.of(pointId), "权限测试"));

        String teacherToken = createDemoUserToken("q_teacher", "TEACHER");
        String studentToken = createDemoUserToken("q_student", "STUDENT");
        String parentToken = createDemoUserToken("q_parent", "PARENT");

        // 未登录 401
        mockMvc.perform(get("/api/questions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        // 管理员与教师可访问教师端接口
        mockMvc.perform(get("/api/questions").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.answer.referenceAnswer").value("C"));
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(teacherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                singleChoicePayload(subjectId, "Q-TEACHER", List.of(pointId), "教师创建"))))
                .andExpect(status().isOk());

        // 学生与家长不可访问教师端接口
        mockMvc.perform(get("/api/questions").header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(get("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                singleChoicePayload(subjectId, "Q-STUDENT", List.of(pointId), "学生尝试创建"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentToken)))
                .andExpect(status().isForbidden());
    }

    private void expectBadRequest(String token, Object payload, String expectedMessage) throws Exception {
        mockMvc.perform(post("/api/questions")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", containsString(expectedMessage)));
    }
}
