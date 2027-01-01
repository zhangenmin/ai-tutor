package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 学生端作业接口集成测试：本人作业范围、答案脱敏边界、提交校验、截止/关闭状态与账号绑定。
 */
@Transactional
class StudentHomeworkControllerIntegrationTest extends AbstractHomeworkIntegrationTest {

    @Autowired
    private SqlSessionTemplate sqlSessionTemplate;

    @Test
    void studentShouldOnlySeeOwnAssignedHomeworkWithSanitizedContent() throws Exception {
        String adminToken = demoAdminToken();
        long subjectId = createSubject(adminToken, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(adminToken, subjectId, null, "KP-STU-1", "有理数", 7, 9);
        long singleId = createPublishedSingleChoice(adminToken, subjectId, pointId,
                "Q-STU-1", "学生端脱敏单选题");
        long shortId = createPublishedShortAnswer(adminToken, subjectId, pointId,
                "Q-STU-2", "学生端脱敏解答题");

        BoundStudent student = createBoundStudent(adminToken, "stu_hw_view", "S-HW-VIEW", "查看学生");
        long publishedId = createHomeworkDraft(adminToken, subjectId, "HW-STU-PUB", "已发布作业",
                futureDue(), questionItems(singleId, 10, shortId, 20)).path("id").asLong();
        // 草稿作业尚未发布：学生不可见
        long draftId = createHomeworkDraft(adminToken, subjectId, "HW-STU-DRAFT", "未发布草稿",
                futureDue(), questionItems(singleId, 5)).path("id").asLong();
        publishHomework(adminToken, publishedId);

        // 发布后才创建并绑定学生档案：不在发布时分配范围内，列表为空、详情 404
        BoundStudent lateStudent = createBoundStudent(adminToken, "stu_hw_late", "S-HW-LATE", "后加入学生");
        mockMvc.perform(get("/api/student/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(lateStudent.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/student/homeworks/{id}", publishedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(lateStudent.token())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("作业不存在"));

        // 学生列表仅返回已分配作业；待提交阶段不泄露得分与评语
        mockMvc.perform(get("/api/student/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(publishedId))
                .andExpect(jsonPath("$.data.records[0].homeworkCode").value("HW-STU-PUB"))
                .andExpect(jsonPath("$.data.records[0].subjectName").value("数学"))
                .andExpect(jsonPath("$.data.records[0].status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.records[0].questionCount").value(2))
                .andExpect(jsonPath("$.data.records[0].totalScore").value(30))
                .andExpect(jsonPath("$.data.records[0].submissionStatus").value("PENDING_SUBMIT"))
                .andExpect(jsonPath("$.data.records[0].canSubmit").value(true))
                .andExpect(jsonPath("$.data.records[0].myScore").doesNotExist())
                .andExpect(jsonPath("$.data.records[0].teacherComment").doesNotExist());
        mockMvc.perform(get("/api/student/homeworks")
                        .param("status", "PENDING_SUBMIT")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/student/homeworks")
                        .param("status", "GRADED")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/student/homeworks")
                        .param("status", "BAD")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("状态取值只能为 PENDING_SUBMIT/PENDING_GRADE/GRADED"));

        // 详情脱敏：仅包含作答所需字段、选项与本人提交状态
        MvcResult detailResult = mockMvc.perform(get("/api/student/homeworks/{id}", publishedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(publishedId))
                .andExpect(jsonPath("$.data.questions", hasSize(2)))
                .andExpect(jsonPath("$.data.questions[0].questionId").value(singleId))
                .andExpect(jsonPath("$.data.questions[0].stem").value("学生端脱敏单选题"))
                .andExpect(jsonPath("$.data.questions[0].score").value(10))
                .andExpect(jsonPath("$.data.questions[0].options", hasSize(4)))
                .andExpect(jsonPath("$.data.questions[0].options[0].optionKey").value("D"))
                .andExpect(jsonPath("$.data.questions[0].options[0].isCorrect").doesNotExist())
                .andExpect(jsonPath("$.data.questions[0].answer").doesNotExist())
                .andExpect(jsonPath("$.data.questions[0].answerData").doesNotExist())
                .andExpect(jsonPath("$.data.questions[0].referenceAnswer").doesNotExist())
                .andExpect(jsonPath("$.data.questions[0].explanation").doesNotExist())
                .andExpect(jsonPath("$.data.questions[0].scoringRubric").doesNotExist())
                .andExpect(jsonPath("$.data.questions[0].correctOptionKeys").doesNotExist())
                .andExpect(jsonPath("$.data.questions[1].questionId").value(shortId))
                .andExpect(jsonPath("$.data.questions[1].answer").doesNotExist())
                .andExpect(jsonPath("$.data.questions[1].options", hasSize(0)))
                .andExpect(jsonPath("$.data.questions[1].knowledgePoints[0].pointName").value("有理数"))
                .andExpect(jsonPath("$.data.submission.status").value("PENDING_SUBMIT"))
                .andExpect(jsonPath("$.data.submission.myScore").doesNotExist())
                .andExpect(jsonPath("$.data.submission.answers", hasSize(0)))
                .andReturn();
        String body = detailResult.getResponse().getContentAsString(StandardCharsets.UTF_8);
        for (String forbidden : List.of("answerData", "referenceAnswer", "explanation",
                "scoringRubric", "correctOptionKeys", "scoringPoints", "isCorrect",
                "x = 2", "步骤完整", "移项后求解")) {
            assertFalse(body.contains(forbidden), "学生端详情不应出现敏感字段或内容: " + forbidden);
        }
        assertTrue(body.contains("学生端脱敏单选题"));

        // 草稿、其他学生未分配作业与不存在作业统一 404
        mockMvc.perform(get("/api/student/homeworks/{id}", draftId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/student/homeworks/{id}", 999999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/student/homeworks/{id}", publishedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(lateStudent.token())))
                .andExpect(status().isNotFound());

        // 学生无法通过额外请求参数切换成他人作业范围（仅按登录账号关联档案）
        mockMvc.perform(get("/api/student/homeworks")
                        .param("studentId", String.valueOf(lateStudent.studentId()))
                        .param("page", "1")
                        .param("size", "10")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void submitShouldValidatePersistAndEnforceStateRules() throws Exception {
        String adminToken = demoAdminToken();
        long subjectId = createSubject(adminToken, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(adminToken, subjectId, null, "KP-STU-2", "一元一次方程", 7, 9);
        long q1 = createPublishedSingleChoice(adminToken, subjectId, pointId, "Q-SUB-1", "提交选择题");
        long q2 = createPublishedShortAnswer(adminToken, subjectId, pointId, "Q-SUB-2", "提交解答题");
        BoundStudent student = createBoundStudent(adminToken, "stu_hw_submit", "S-HW-SUBMIT", "提交学生");
        BoundStudent other = createBoundStudent(adminToken, "stu_hw_other", "S-HW-OTHER", "其他学生");

        long homeworkId = createHomeworkDraft(adminToken, subjectId, "HW-SUB-1", "提交校验作业",
                futureDue(), questionItems(q1, 10, q2, 15)).path("id").asLong();
        publishHomework(adminToken, homeworkId);

        // 提交参数校验
        mockMvc.perform(post("/api/student/homeworks/{id}/submit", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("answers: 作答列表不能为空"));
        mockMvc.perform(post("/api/student/homeworks/{id}/submit", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "answers", studentAnswers(999999L, "x")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("answers: 题目不属于当前作业"));
        mockMvc.perform(post("/api/student/homeworks/{id}/submit", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "answers", studentAnswers(q1, "C", q1, "A")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("answers: 同一题目不能重复作答"));
        mockMvc.perform(post("/api/student/homeworks/{id}/submit", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "answers", studentAnswers(q1, "x".repeat(20001))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("answers[0].answerContent: 作答内容长度不能超过 20000 个字符"));

        // 仅提交 q1，q2 按未作答保存；状态进入待批改，未批改不返回得分与批注
        mockMvc.perform(post("/api/student/homeworks/{id}/submit", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "answers", studentAnswers(q1, "  C  ")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.submission.status").value("PENDING_GRADE"))
                .andExpect(jsonPath("$.data.submission.submittedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.submission.myScore").doesNotExist())
                .andExpect(jsonPath("$.data.submission.teacherComment").doesNotExist())
                .andExpect(jsonPath("$.data.submission.answers", hasSize(2)))
                .andExpect(jsonPath("$.data.submission.answers[0].questionId").value(q1))
                .andExpect(jsonPath("$.data.submission.answers[0].answerContent").value("C"))
                .andExpect(jsonPath("$.data.submission.answers[0].score").doesNotExist())
                .andExpect(jsonPath("$.data.submission.answers[0].comment").doesNotExist())
                .andExpect(jsonPath("$.data.submission.answers[1].questionId").value(q2))
                .andExpect(jsonPath("$.data.submission.answers[1].answerContent").value(""))
                .andExpect(jsonPath("$.data.submission.answers[1].score").doesNotExist());

        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM homework_submission_answer WHERE homework_id = ? AND deleted = 0",
                Integer.class, homeworkId));
        assertEquals("", jdbcTemplate.queryForObject(
                "SELECT answer_content FROM homework_submission_answer WHERE homework_id = ? AND question_id = ?",
                String.class, homeworkId, q2));
        assertEquals("PENDING_SUBMIT", jdbcTemplate.queryForObject(
                "SELECT status FROM homework_submission WHERE homework_id = ? AND student_id = ?",
                String.class, homeworkId, other.studentId()));

        // 重复提交 409；列表状态筛选与 canSubmit 同步
        mockMvc.perform(post("/api/student/homeworks/{id}/submit", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "answers", studentAnswers(q1, "A", q2, "x = 2")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("作业已提交，不可重复提交"));
        mockMvc.perform(get("/api/student/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submission.status").value("PENDING_GRADE"))
                .andExpect(jsonPath("$.data.questions[0].answer").doesNotExist());
        mockMvc.perform(get("/api/student/homeworks")
                        .param("status", "PENDING_GRADE")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].canSubmit").value(false));

        // 截止时间已过：待提交学生不可提交，列表 canSubmit=false
        long expiredId = createHomeworkDraft(adminToken, subjectId, "HW-SUB-EXPIRED", "已截止作业",
                futureDue(), questionItems(q1, 5)).path("id").asLong();
        publishHomework(adminToken, expiredId);
        jdbcTemplate.update("UPDATE homework SET due_at = ? WHERE id = ?",
                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).minusMinutes(1), expiredId);
        sqlSessionTemplate.clearCache();
        mockMvc.perform(post("/api/student/homeworks/{id}/submit", expiredId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(other.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("作业已截止，无法提交"));
        mockMvc.perform(get("/api/student/homeworks")
                        .param("status", "PENDING_SUBMIT")
                        .header(HttpHeaders.AUTHORIZATION, bearer(other.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[?(@.id == " + expiredId + ")].canSubmit")
                        .value(false));

        // 已关闭作业：学生不可提交（即便截止时间尚未到）
        long closedId = createHomeworkDraft(adminToken, subjectId, "HW-SUB-CLOSED", "已关闭作业",
                futureDue(), questionItems(q1, 5)).path("id").asLong();
        publishHomework(adminToken, closedId);
        mockMvc.perform(post("/api/homeworks/{id}/close", closedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/student/homeworks/{id}/submit", closedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(other.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("作业已关闭，无法提交"));
        mockMvc.perform(get("/api/student/homeworks/{id}", closedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(other.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.submission.status").value("PENDING_SUBMIT"));

        // 空作答也允许提交（全部按未作答保存）
        long emptyId = createHomeworkDraft(adminToken, subjectId, "HW-SUB-EMPTY", "空白提交作业",
                futureDue(), questionItems(q1, 5)).path("id").asLong();
        publishHomework(adminToken, emptyId);
        mockMvc.perform(post("/api/student/homeworks/{id}/submit", emptyId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submission.status").value("PENDING_GRADE"))
                .andExpect(jsonPath("$.data.submission.answers[0].answerContent").value(""));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM homework_submission WHERE homework_id = ? AND student_id = ? "
                        + "AND status = 'PENDING_GRADE' AND total_score IS NULL AND graded_at IS NULL",
                Integer.class, emptyId, student.studentId()));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM homework_submission_answer WHERE homework_id = ? AND score IS NULL",
                Integer.class, emptyId));
    }

    @Test
    void submissionOwnershipBindingAndCrossStudentIsolationShouldBeEnforced() throws Exception {
        String adminToken = demoAdminToken();
        long subjectId = createSubject(adminToken, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(adminToken, subjectId, null, "KP-STU-3", "几何", 7, 9);
        long q1 = createPublishedSingleChoice(adminToken, subjectId, pointId, "Q-OWN-1", "归属题");
        BoundStudent student = createBoundStudent(adminToken, "stu_hw_own", "S-HW-OWN", "归属学生");
        BoundStudent other = createBoundStudent(adminToken, "stu_hw_other2", "S-HW-OTHER2", "另一学生");
        long homeworkId = createHomeworkDraft(adminToken, subjectId, "HW-OWN-1", "归属作业",
                futureDue(), questionItems(q1, 10)).path("id").asLong();
        publishHomework(adminToken, homeworkId);

        // 学生若在请求体中伪造 studentId，也只会写入本人提交记录
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("studentId", other.studentId());
        payload.put("answers", studentAnswers(q1, "A"));
        MvcResult submitResult = mockMvc.perform(post("/api/student/homeworks/{id}/submit", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submission.status").value("PENDING_GRADE"))
                .andReturn();
        JsonNode submitted = readData(submitResult);
        long studentSubmissionId = submitted.path("submission").path("id").asLong();
        assertEquals("PENDING_GRADE", jdbcTemplate.queryForObject(
                "SELECT status FROM homework_submission WHERE id = ? AND student_id = ?",
                String.class, studentSubmissionId, student.studentId()));
        assertEquals("PENDING_SUBMIT", jdbcTemplate.queryForObject(
                "SELECT status FROM homework_submission WHERE homework_id = ? AND student_id = ?",
                String.class, homeworkId, other.studentId()));

        // 教师只能通过本人作业路径查看提交；跨作业/不存在提交 404
        mockMvc.perform(get("/api/student/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(other.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submission.status").value("PENDING_SUBMIT"))
                .andExpect(jsonPath("$.data.submission.answers", hasSize(0)));
        long otherHomeworkId = createHomeworkDraft(adminToken, subjectId, "HW-OWN-2", "归属作业二",
                futureDue(), questionItems(q1, 5)).path("id").asLong();
        publishHomework(adminToken, otherHomeworkId);
        mockMvc.perform(get("/api/homeworks/{id}/submissions/{sid}", otherHomeworkId, studentSubmissionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("作业提交不存在"));
        mockMvc.perform(get("/api/homeworks/{id}/submissions/{sid}", homeworkId, 999999L)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isNotFound());

        // 更新学生档案解除绑定后学生端 403；重新绑定后恢复
        Map<String, Object> unbind = new LinkedHashMap<>();
        unbind.put("studentNo", "S-HW-OWN");
        unbind.put("name", "归属学生");
        unbind.put("userId", null);
        mockMvc.perform(put("/api/students/{id}", student.studentId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unbind)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").doesNotExist());
        mockMvc.perform(get("/api/student/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("当前账号未关联学生档案，请联系管理员"));

        Map<String, Object> rebind = new LinkedHashMap<>();
        rebind.put("studentNo", "S-HW-OWN");
        rebind.put("name", "归属学生");
        rebind.put("userId", student.userId());
        mockMvc.perform(put("/api/students/{id}", student.studentId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rebind)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(student.userId()));
        mockMvc.perform(get("/api/student/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        // 跨租户账号不可绑定到当前租户学生档案
        long tenantBId = createSecondTenantAccount();
        long tenantBUser = createUser(tenantBId, "stu_b_bind", STUDENT_PASSWORD, "STUDENT");
        Map<String, Object> crossTenantBind = new LinkedHashMap<>();
        crossTenantBind.put("studentNo", "S-HW-CROSS");
        crossTenantBind.put("name", "跨租户绑定");
        crossTenantBind.put("userId", tenantBUser);
        mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossTenantBind)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("userId: 关联账号不存在或不属于当前租户"));
    }
}
