package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 教师端作业接口集成测试：草稿 CRUD/校验、发布/关闭状态机、提交生成、人工批改、租户隔离与角色权限。
 */
@Transactional
class HomeworkControllerIntegrationTest extends AbstractHomeworkIntegrationTest {

    private Map<String, Object> gradeItem(long questionId, int score, String comment) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("questionId", questionId);
        item.put("score", score);
        item.put("comment", comment);
        return item;
    }

    private Map<String, Object> gradePayload(String teacherComment, List<Map<String, Object>> answers) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("teacherComment", teacherComment);
        payload.put("answers", answers);
        return payload;
    }

    @Test
    void draftLifecycleShouldValidateQuestionsUpdateAndDelete() throws Exception {
        String token = demoAdminToken();
        long mathId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long physicsId = createSubject(token, "PHY", "物理", "JUNIOR", 7, 9);
        long pointId = createPoint(token, mathId, null, "KP-1", "有理数", 7, 9);
        long physicsPointId = createPoint(token, physicsId, null, "KP-PHY", "力学", 7, 9);
        long q1 = createPublishedSingleChoice(token, mathId, pointId, "Q-HW-1", "有理数单选题");
        long q2 = createPublishedShortAnswer(token, mathId, pointId, "Q-HW-2", "解答题题干");
        long draftQuestion = createQuestion(token,
                trueFalsePayload(mathId, "Q-HW-DRAFT", List.of(pointId), "未发布题目"));
        long otherSubjectQuestion = createPublishedSingleChoice(token, physicsId, physicsPointId,
                "Q-HW-PHY", "物理题");
        assertTrue(draftQuestion > 0 && otherSubjectQuestion > 0);

        String due = futureDue();
        JsonNode created = createHomeworkDraft(token, mathId, "HW-MATH-1", "有理数巩固练习",
                due, questionItems(q1, 10, q2, 20));
        long homeworkId = created.path("id").asLong();
        assertEquals("DRAFT", created.path("status").asText());
        assertEquals("数学", created.path("subjectName").asText());
        assertEquals(30, created.path("totalScore").asInt());
        assertEquals(2, created.path("questionCount").asInt());
        assertEquals(0, created.path("submissionCount").asInt());
        assertEquals(0, created.path("pendingSubmitCount").asInt());
        assertEquals(q1, created.path("questions").path(0).path("questionId").asLong());
        assertEquals(10, created.path("questions").path(0).path("score").asInt());
        assertEquals(0, created.path("questions").path(0).path("sortOrder").asInt());
        assertEquals("C", created.path("questions").path(0).path("answer").path("answerData")
                .path("correctOptionKeys").path(0).asText());
        assertTrue(created.path("questions").path(0).path("answer").path("explanation").asText()
                .contains("有理数"));
        assertEquals(q2, created.path("questions").path(1).path("questionId").asLong());
        assertEquals(1, created.path("questions").path(1).path("sortOrder").asInt());
        assertEquals(4, created.path("questions").path(0).path("options").size());

        // 作业编码租户内唯一
        mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkPayload(
                                mathId, "HW-MATH-1", "重复编码", due, questionItems(q1, 5)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("作业编码已存在：HW-MATH-1"));

        // 参数校验 400 聚合文案
        Map<String, Object> invalid = homeworkPayload(mathId, "HW-BAD", " ", due, List.of());
        invalid.put("homeworkCode", " ");
        mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", allOf(
                        containsString("homeworkCode: 作业编码不能为空"),
                        containsString("title: 作业标题不能为空"),
                        containsString("questions: 作业题目不能为空"))));

        mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkPayload(
                                mathId, "HW-SCORE", "分值越界", due, questionItems(q1, 0)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("questions[0].score: 题目分值只能为 1-100"));

        // 题目规则校验
        mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkPayload(
                                mathId, "HW-DUP-Q", "重复题目", due, questionItems(q1, 5, q1, 5)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("questions: 同一题目不能重复"));

        mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkPayload(
                                mathId, "HW-DRAFT-Q", "未发布题目", due, questionItems(draftQuestion, 5)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("questions: 只能选择已发布题目"));

        mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkPayload(
                                mathId, "HW-OTHER-SUBJECT", "跨科目题目", due,
                                questionItems(otherSubjectQuestion, 5)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("questions: 题目不属于当前作业科目"));

        mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkPayload(
                                mathId, "HW-MISSING-Q", "不存在题目", due, questionItems(999999L, 5)))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("题目不存在"));

        // 更新草稿：移除 q1 仅保留 q2，随后重新加入 q1 验证逻辑删除行恢复与顺序/分值更新
        MvcResult updateToOne = mockMvc.perform(put("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkUpdatePayload(
                                "仅保留解答题", futureDue(), questionItems(q2, 25)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("仅保留解答题"))
                .andExpect(jsonPath("$.data.totalScore").value(25))
                .andExpect(jsonPath("$.data.questionCount").value(1))
                .andExpect(jsonPath("$.data.questions", hasSize(1)))
                .andExpect(jsonPath("$.data.questions[0].questionId").value(q2))
                .andReturn();
        assertNotNull(updateToOne);
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM homework_question WHERE homework_id = ? AND question_id = ?",
                Integer.class, homeworkId, q1));

        mockMvc.perform(put("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkUpdatePayload(
                                "恢复两道题目", futureDue(), questionItems(q2, 30, q1, 15)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalScore").value(45))
                .andExpect(jsonPath("$.data.questions", hasSize(2)))
                .andExpect(jsonPath("$.data.questions[0].questionId").value(q2))
                .andExpect(jsonPath("$.data.questions[0].score").value(30))
                .andExpect(jsonPath("$.data.questions[1].questionId").value(q1))
                .andExpect(jsonPath("$.data.questions[1].score").value(15));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT deleted FROM homework_question WHERE homework_id = ? AND question_id = ?",
                Integer.class, homeworkId, q1));

        // 可选已发布题目（仅当前发布版本，不含草稿/其他科目）
        mockMvc.perform(get("/api/homeworks/question-options")
                        .param("subjectId", String.valueOf(mathId))
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[?(@.id == " + q1 + ")].questionCode").value("Q-HW-1"))
                .andExpect(jsonPath("$.data[?(@.id == " + q2 + ")].questionCode").value("Q-HW-2"));
        mockMvc.perform(get("/api/homeworks/question-options")
                        .param("subjectId", String.valueOf(mathId))
                        .param("keyword", "解答题题干")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(q2))
                .andExpect(jsonPath("$.data[0].versionNo").value(1));

        // 列表与筛选
        mockMvc.perform(get("/api/homeworks")
                        .param("keyword", "恢复")
                        .param("subjectId", String.valueOf(mathId))
                        .param("status", "DRAFT")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(homeworkId))
                .andExpect(jsonPath("$.data.records[0].questionCount").value(2))
                .andExpect(jsonPath("$.data.records[0].submissionCount").value(0));
        mockMvc.perform(get("/api/homeworks").param("status", "BAD")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("状态取值只能为 DRAFT/PUBLISHED/CLOSED"));

        // 删除草稿后 404，编码可复用
        mockMvc.perform(delete("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("作业不存在"));
        mockMvc.perform(delete("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound());
        JsonNode recreated = createHomeworkDraft(token, mathId, "HW-MATH-1", "复用编码",
                due, questionItems(q1, 10));
        assertTrue(recreated.path("id").asLong() > homeworkId);
    }

    @Test
    void publishCloseShouldGenerateSubmissionsAndEnforceStateRules() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(token, subjectId, null, "KP-1", "有理数", 7, 9);
        long q1 = createPublishedSingleChoice(token, subjectId, pointId, "Q-PUB-1", "发布题目");

        BoundStudent student = createBoundStudent(token, "stu_pub", "S-HW-PUB", "提交学生");
        assertTrue(student.studentId() > 0);
        createStudentProfile(token, "S-HW-ACTIVE", "在读无账号学生", null);
        jdbcTemplate.update("""
                INSERT INTO student (tenant_id, student_no, name, gender, status)
                VALUES (?, 'S-HW-ARCHIVED', '归档学生', 0, 0)
                """, demoTenantId());

        JsonNode draft = createHomeworkDraft(token, subjectId, "HW-PUB-1", "发布流程作业",
                futureDue(), questionItems(q1, 10));
        long homeworkId = draft.path("id").asLong();

        JsonNode published = publishHomework(token, homeworkId);
        assertEquals("PUBLISHED", published.path("status").asText());
        assertTrue(published.path("publishedAt").asText().length() > 0);
        assertFalse(published.path("publishedBy").isMissingNode());
        // 当前租户在读学生：种子学生 + 新建提交学生 + 新建无账号学生 = 3（归档学生不生成）
        assertEquals(3, published.path("submissionCount").asInt());
        assertEquals(3, published.path("pendingSubmitCount").asInt());
        assertEquals(0, published.path("pendingGradeCount").asInt());
        assertEquals(0, published.path("gradedCount").asInt());
        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM homework_submission WHERE homework_id = ? AND deleted = 0",
                Integer.class, homeworkId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM homework_submission WHERE homework_id = ? AND student_id = "
                        + "(SELECT id FROM student WHERE student_no = 'S-HW-ARCHIVED' AND deleted = 0)",
                Integer.class, homeworkId));
        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM homework_submission WHERE homework_id = ? AND status = 'PENDING_SUBMIT'",
                Integer.class, homeworkId));

        // 重复发布/发布后编辑均冲突
        mockMvc.perform(post("/api/homeworks/{id}/publish", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("作业已发布，不可重复发布"));
        mockMvc.perform(put("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkUpdatePayload(
                                "修改已发布作业", futureDue(), questionItems(q1, 20)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("只有草稿作业可以编辑"));

        // 提交列表筛选与分页
        mockMvc.perform(get("/api/homeworks/{id}/submissions", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.records", hasSize(3)));
        mockMvc.perform(get("/api/homeworks/{id}/submissions", homeworkId)
                        .param("studentKeyword", "S-HW-PUB")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].studentNo").value("S-HW-PUB"))
                .andExpect(jsonPath("$.data.records[0].studentName").value("提交学生"))
                .andExpect(jsonPath("$.data.records[0].status").value("PENDING_SUBMIT"))
                .andExpect(jsonPath("$.data.records[0].totalScore").doesNotExist());
        mockMvc.perform(get("/api/homeworks/{id}/submissions", homeworkId)
                        .param("status", "GRADED")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/homeworks/{id}/submissions", homeworkId)
                        .param("status", "BAD")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("状态取值只能为 PENDING_SUBMIT/PENDING_GRADE/GRADED"));

        // 关闭状态机
        mockMvc.perform(post("/api/homeworks/{id}/close", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));
        mockMvc.perform(post("/api/homeworks/{id}/close", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("作业已关闭，不可重复关闭"));
        mockMvc.perform(post("/api/homeworks/{id}/publish", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("已关闭的作业不可发布"));

        // 草稿不可关闭、截止时间已过不可发布
        long draftId = createHomeworkDraft(token, subjectId, "HW-PUB-2", "草稿关闭校验",
                futureDue(), questionItems(q1, 5)).path("id").asLong();
        mockMvc.perform(post("/api/homeworks/{id}/close", draftId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("只有已发布作业可以关闭"));
        long pastDueId = createHomeworkDraft(token, subjectId, "HW-PUB-3", "过期草稿",
                pastDue(), questionItems(q1, 5)).path("id").asLong();
        mockMvc.perform(post("/api/homeworks/{id}/publish", pastDueId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("作业截止时间已过，无法发布"));

        // 列表状态筛选为 CLOSED
        mockMvc.perform(get("/api/homeworks").param("status", "CLOSED")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(homeworkId))
                .andExpect(jsonPath("$.data.records[0].gradedCount").value(0));
    }

    @Test
    void teacherGradingShouldEnforceManualStateMachineAndValidation() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(token, subjectId, null, "KP-1", "有理数", 7, 9);
        long q1 = createPublishedSingleChoice(token, subjectId, pointId, "Q-GRADE-1", "选择作答");
        long q2 = createPublishedShortAnswer(token, subjectId, pointId, "Q-GRADE-2", "解答作答");
        BoundStudent student = createBoundStudent(token, "stu_grade", "S-HW-GRADE", "批改学生");

        long homeworkId = createHomeworkDraft(token, subjectId, "HW-GRADE-1", "人工批改作业",
                futureDue(), questionItems(q1, 10, q2, 15)).path("id").asLong();
        publishHomework(token, homeworkId);

        JsonNode submissions = readData(mockMvc.perform(get("/api/homeworks/{id}/submissions", homeworkId)
                        .param("studentKeyword", "S-HW-GRADE")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn());
        long submissionId = submissions.path("records").path(0).path("id").asLong();
        assertEquals("PENDING_SUBMIT", submissions.path("records").path(0).path("status").asText());

        // 待提交不可批改
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradePayload("提前批改",
                                List.of(gradeItem(q1, 5, null), gradeItem(q2, 5, null))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("学生尚未提交作业，无法批改"));
        mockMvc.perform(get("/api/homeworks/{id}/submissions/{sid}", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_SUBMIT"))
                .andExpect(jsonPath("$.data.answers", hasSize(2)))
                .andExpect(jsonPath("$.data.answers[0].answerContent").doesNotExist())
                .andExpect(jsonPath("$.data.answers[0].referenceAnswer").doesNotExist())
                .andExpect(jsonPath("$.data.answers[0].answer.referenceAnswer").isNotEmpty())
                .andExpect(jsonPath("$.data.totalScore").doesNotExist());

        // 学生提交
        mockMvc.perform(post("/api/student/homeworks/{id}/submit", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "answers", studentAnswers(q1, "C", q2, "x = 2")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submission.status").value("PENDING_GRADE"));

        // 教师查看提交详情
        mockMvc.perform(get("/api/homeworks/{id}/submissions/{sid}", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_GRADE"))
                .andExpect(jsonPath("$.data.studentNo").value("S-HW-GRADE"))
                .andExpect(jsonPath("$.data.answers[0].answerContent").value("C"))
                .andExpect(jsonPath("$.data.answers[1].answerContent").value("x = 2"))
                .andExpect(jsonPath("$.data.answers[0].score").doesNotExist())
                .andExpect(jsonPath("$.data.answers[0].maxScore").value(10))
                .andExpect(jsonPath("$.data.homeworkTotalScore").value(25))
                .andExpect(jsonPath("$.data.answers[0].answer.explanation").isNotEmpty());

        // 批改参数校验
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradePayload(null,
                                List.of(gradeItem(q1, 8, null))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("answers: 必须为作业全部题目评分"));
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradePayload(null,
                                List.of(gradeItem(q1, 8, null), gradeItem(q1, 9, null))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("answers: 同一题目不能重复评分"));
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradePayload(null,
                                List.of(gradeItem(q1, 8, null), gradeItem(999999L, 9, null))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("answers: 题目不属于当前作业"));
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradePayload(null,
                                List.of(gradeItem(q1, 11, null), gradeItem(q2, 9, null))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("answers: 题目 " + q1 + " 得分必须在 0-10 之间"));
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradePayload(null,
                                List.of(gradeItem(q1, 8, null), gradeItem(q2, 9, null),
                                        gradeItem(999999L, 0, null))))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradePayload(null, List.of()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("answers: 逐题评分不能为空"));
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradePayload(null,
                                List.of(gradeItem(q1, -1, null), gradeItem(q2, 9, null))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        // 正常人工批改
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradePayload("整体不错",
                                List.of(gradeItem(q1, 8, "选择正确"), gradeItem(q2, 12, "步骤基本完整"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("GRADED"))
                .andExpect(jsonPath("$.data.totalScore").value(20))
                .andExpect(jsonPath("$.data.homeworkTotalScore").value(25))
                .andExpect(jsonPath("$.data.teacherComment").value("整体不错"))
                .andExpect(jsonPath("$.data.gradedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.gradedBy").isNumber())
                .andExpect(jsonPath("$.data.answers[0].score").value(8))
                .andExpect(jsonPath("$.data.answers[0].comment").value("选择正确"))
                .andExpect(jsonPath("$.data.answers[1].score").value(12))
                .andExpect(jsonPath("$.data.answers[1].comment").value("步骤基本完整"))
                .andExpect(jsonPath("$.data.answers[0].answerContent").value("C"));

        // 重复批改冲突
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homeworkId, submissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(gradePayload("再次批改",
                                List.of(gradeItem(q1, 10, null), gradeItem(q2, 15, null))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("作业已批改，不可重复批改"));

        // 数据库落库验证
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT status, total_score, teacher_comment FROM homework_submission WHERE id = ?",
                submissionId);
        assertEquals("GRADED", row.get("status"));
        assertEquals(20, ((Number) row.get("total_score")).intValue());
        assertEquals("整体不错", row.get("teacher_comment"));
        assertEquals(8, jdbcTemplate.queryForObject(
                "SELECT score FROM homework_submission_answer WHERE submission_id = ? AND question_id = ?",
                Integer.class, submissionId, q1));
        assertEquals(12, jdbcTemplate.queryForObject(
                "SELECT score FROM homework_submission_answer WHERE submission_id = ? AND question_id = ?",
                Integer.class, submissionId, q2));

        // 学生端可见批改结果；已批改筛选统计正确
        mockMvc.perform(get("/api/student/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submission.status").value("GRADED"))
                .andExpect(jsonPath("$.data.submission.myScore").value(20))
                .andExpect(jsonPath("$.data.submission.teacherComment").value("整体不错"))
                .andExpect(jsonPath("$.data.submission.answers[0].score").value(8))
                .andExpect(jsonPath("$.data.submission.answers[1].score").value(12));
        mockMvc.perform(get("/api/homeworks/{id}/submissions", homeworkId)
                        .param("studentKeyword", "S-HW-GRADE")
                        .param("status", "GRADED")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].totalScore").value(20))
                .andExpect(jsonPath("$.data.records[0].gradedAt").isNotEmpty());
        mockMvc.perform(get("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submissionCount").value(2))
                .andExpect(jsonPath("$.data.pendingSubmitCount").value(1))
                .andExpect(jsonPath("$.data.gradedCount").value(1));
    }

    @Test
    void publishedHomeworkShouldLockQuestionVersionAndRejectOfflineQuestion() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(token, subjectId, null, "KP-1", "有理数", 7, 9);
        long questionId = createPublishedSingleChoice(token, subjectId, pointId, "Q-VER-1", "版本 v1 题干");

        long homeworkId = createHomeworkDraft(token, subjectId, "HW-VER-1", "版本锁定作业",
                futureDue(), questionItems(questionId, 10)).path("id").asLong();
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT v.version_no FROM homework_question hq JOIN question_version v "
                        + "ON v.id = hq.question_version_id WHERE hq.homework_id = ? AND hq.question_id = ?",
                Integer.class, homeworkId, questionId));

        // 草稿期间题目升级发布 v2：发布作业时刷新并锁定为 v2
        Map<String, Object> updatedQuestion = singleChoicePayload(
                subjectId, "Q-VER-1", List.of(pointId), "版本 v2 题干");
        updatedQuestion.put("options", new ArrayList<>(List.of(option("A", "新选项 A", 10),
                option("B", "新选项 B", 20), option("C", "新选项 C", 30), option("D", "新选项 D", 40))));
        updatedQuestion.put("answer", answer(
                new LinkedHashMap<>(Map.of("correctOptionKeys", List.of("A"))),
                null, "v2 解析", null));
        mockMvc.perform(put("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatedQuestion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNo").value(2));
        publishQuestion(token, questionId);
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT version_no FROM question_version WHERE question_id = ? AND status = 'PUBLISHED'",
                Integer.class, questionId));

        publishHomework(token, homeworkId);
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT v.version_no FROM homework_question hq JOIN question_version v "
                        + "ON v.id = hq.question_version_id WHERE hq.homework_id = ? AND hq.question_id = ?",
                Integer.class, homeworkId, questionId));

        // 发布后题目再升级 v3：作业历史版本仍为 v2
        Map<String, Object> v3Question = singleChoicePayload(
                subjectId, "Q-VER-1", List.of(pointId), "版本 v3 题干");
        v3Question.put("options", new ArrayList<>(List.of(option("A", "V3 选项 A", 10),
                option("B", "V3 选项 B", 20), option("C", "V3 选项 C", 30), option("D", "V3 选项 D", 40))));
        v3Question.put("answer", answer(
                new LinkedHashMap<>(Map.of("correctOptionKeys", List.of("B"))),
                null, "v3 解析", null));
        mockMvc.perform(put("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(v3Question)))
                .andExpect(status().isOk());
        publishQuestion(token, questionId);
        mockMvc.perform(get("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questions[0].stem").value("版本 v2 题干"))
                .andExpect(jsonPath("$.data.questions[0].answer.referenceAnswer").value("A"));

        // 下架前创建草稿；题目归档后：已发布作业仍可查看 v2，新草稿不可选择已归档题目，旧草稿发布失败
        long draftId = createHomeworkDraft(token, subjectId, "HW-VER-3", "下架前草稿",
                futureDue(), questionItems(questionId, 5)).path("id").asLong();
        mockMvc.perform(post("/api/questions/{id}/archive", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questions[0].stem").value("版本 v2 题干"));

        mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkPayload(
                                subjectId, "HW-VER-2", "选择归档题目", futureDue(),
                                questionItems(questionId, 5)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("questions: 只能选择已发布题目"));

        mockMvc.perform(post("/api/homeworks/{id}/publish", draftId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("无法发布作业")));
    }

    @Test
    void permissionsTenantIsolationAndStudentBindingShouldBeEnforced() throws Exception {
        String adminToken = demoAdminToken();
        long subjectId = createSubject(adminToken, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(adminToken, subjectId, null, "KP-1", "有理数", 7, 9);
        long questionId = createPublishedSingleChoice(adminToken, subjectId, pointId, "Q-PERM-1", "权限题目");
        BoundStudent student = createBoundStudent(adminToken, "stu_hw_perm", "S-HW-PERM", "权限学生");
        long homeworkId = createHomeworkDraft(adminToken, subjectId, "HW-PERM-1", "权限作业",
                futureDue(), questionItems(questionId, 10)).path("id").asLong();

        String teacherToken = createDemoUserToken("tea_hw_perm", "TEACHER");
        String parentToken = createDemoUserToken("par_hw_perm", "PARENT");

        // 未登录 401
        mockMvc.perform(get("/api/homeworks")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/student/homeworks")).andExpect(status().isUnauthorized());

        // 角色隔离
        mockMvc.perform(get("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(teacherToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(teacherToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/homeworks/{id}/publish", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/student/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/student/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(teacherToken)))
                .andExpect(status().isForbidden());

        // 未关联学生档案的 STUDENT 账号访问学生端作业 -> 403
        String unboundStudentToken = createDemoUserToken("stu_hw_unbound", "STUDENT");
        mockMvc.perform(get("/api/student/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(unboundStudentToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("当前账号未关联学生档案，请联系管理员"));

        // 学生档案关联账号校验：仅 STUDENT 角色、同租户、不可重复绑定
        Map<String, Object> teacherBind = new LinkedHashMap<>();
        teacherBind.put("studentNo", "S-HW-BIND-1");
        teacherBind.put("name", "非法绑定教师");
        teacherBind.put("userId", student.userId());
        // 用教师账号 ID 绑定学生档案
        Long teacherUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = 'tea_hw_perm' AND tenant_id = ?",
                Long.class, demoTenantId());
        teacherBind.put("userId", teacherUserId);
        mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(teacherBind)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("userId: 仅可关联学生角色账号"));

        Map<String, Object> duplicateBind = new LinkedHashMap<>();
        duplicateBind.put("studentNo", "S-HW-BIND-2");
        duplicateBind.put("name", "重复绑定学生");
        duplicateBind.put("userId", student.userId());
        mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateBind)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("该账号已关联其他学生档案"));

        // 跨租户隔离：租户 B 无法读取/操作租户 A 的作业、科目、题目，但可复用同一作业编码
        long tenantBId = createSecondTenantAccount();
        String tokenB = login("tenant-b", "admin_b", "TenantB@123456");
        mockMvc.perform(get("/api/homeworks").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("作业不存在"));
        mockMvc.perform(get("/api/homeworks/{id}/submissions", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/homeworks/{id}/publish", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkPayload(
                                subjectId, "HW-B", "跨租户科目", futureDue(), questionItems(questionId, 5)))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("科目不存在"));

        long subjectB = createSubject(tokenB, "MATH", "B 数学", "JUNIOR", 7, 9);
        mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(homeworkPayload(
                                subjectB, "HW-B", "跨租户题目", futureDue(), questionItems(questionId, 5)))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("题目不存在"));
        long pointB = createPoint(tokenB, subjectB, null, "KP-B", "B 知识点", 7, 9);
        long questionB = createPublishedSingleChoice(tokenB, subjectB, pointB, "Q-B", "B 租户题目");
        JsonNode homeworkB = createHomeworkDraft(tokenB, subjectB, "HW-PERM-1", "B 租户同编码作业",
                futureDue(), questionItems(questionB, 5));
        assertEquals("DRAFT", homeworkB.path("status").asText());
        assertTrue(homeworkB.path("id").asLong() > 0);
        assertTrue(tenantBId > 0);

        // 租户 B 的学生无法读取租户 A 的作业
        long userB = createUser(tenantBId, "stu_b", STUDENT_PASSWORD, "STUDENT");
        jdbcTemplate.update("""
                INSERT INTO student (tenant_id, student_no, name, gender, status, user_id)
                VALUES (?, 'S-B-1', 'B 学生', 0, 1, ?)
                """, tenantBId, userB);
        String studentBToken = login("tenant-b", "stu_b", STUDENT_PASSWORD);
        mockMvc.perform(get("/api/student/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentBToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/student/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(studentBToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/student/homeworks/{id}", homeworkB.path("id").asLong())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isNotFound());
    }
}
