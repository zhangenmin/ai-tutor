package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Transactional
class WrongQuestionControllerIntegrationTest extends AbstractHomeworkIntegrationTest {

    private static final String MINE = "/api/student/wrong-questions";
    private static final String TEACHER = "/api/wrong-questions";

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void archiveCountMismatchRollsBackGradeAndEveryArchivedAnswer() throws Exception {
        // Commit fixtures, then execute grade in the ordinary request-owned transaction.
        String tenantCode = "wb-rollback-" + UUID.randomUUID().toString().substring(0, 8);
        long tenant = jdbcTemplate.queryForObject(
                "INSERT INTO sys_tenant (tenant_code, tenant_name, plan_code, status) "
                        + "VALUES (?, '错题回滚测试租户', 'FREE', 1) RETURNING id", Long.class, tenantCode);
        try {
            createUser(tenant, "wb_admin", STUDENT_PASSWORD, "TENANT_ADMIN");
            long studentUser = createUser(tenant, "wb_student", STUDENT_PASSWORD, "STUDENT");
            String admin = login(tenantCode, "wb_admin", STUDENT_PASSWORD);
            String studentToken = login(tenantCode, "wb_student", STUDENT_PASSWORD);
            createStudentProfile(admin, "WB-STU", "回滚测试学生", studentUser);
            long subject = createSubject(admin, "WB-ROLLBACK", "归档回滚", "JUNIOR", 7, 9);
            long point = createPoint(admin, subject, null, "WB-RB-KP", "知识点", 7, 9);
            long first = createPublishedSingleChoice(admin, subject, point, "WB-RB-1", "第一题");
            long skipped = createPublishedSingleChoice(admin, subject, point, "WB-RB-2", "第二题");
            long homework = createHomeworkDraft(admin, subject, "HW-WB-RB", "归档回滚测试", futureDue(),
                    questionItems(first, 10, skipped, 10)).path("id").asLong();
            publishHomework(admin, homework);
            MvcResult submitted = mockMvc.perform(post("/api/student/homeworks/{id}/submit", homework)
                            .header(HttpHeaders.AUTHORIZATION, bearer(studentToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("answers", studentAnswers(first, "A")))))
                    .andExpect(status().isOk()).andReturn();
            long submission = readData(submitted).path("submission").path("id").asLong();
            jdbcTemplate.execute("""
                    CREATE FUNCTION wrong_book_test_skip_archive() RETURNS trigger LANGUAGE plpgsql AS $$
                    BEGIN
                        RETURN NULL;
                    END;
                    $$;
                    """);
            jdbcTemplate.execute("CREATE TRIGGER wrong_book_test_skip_archive BEFORE INSERT ON wrong_question "
                    + "FOR EACH ROW WHEN (NEW.question_id = " + skipped + ") "
                    + "EXECUTE FUNCTION wrong_book_test_skip_archive()");
            String grade = objectMapper.writeValueAsString(Map.of("answers", List.of(
                    Map.of("questionId", first, "score", 1), Map.of("questionId", skipped, "score", 0))));
            mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homework, submission)
                            .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON).content(grade))
                    .andExpect(status().isInternalServerError());
            assertEquals("PENDING_GRADE", jdbcTemplate.queryForObject(
                    "SELECT status FROM homework_submission WHERE id=?", String.class, submission));
            assertEquals(2, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM homework_submission_answer WHERE submission_id=? AND score IS NULL",
                    Integer.class, submission));
            assertEquals(0, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM wrong_question WHERE submission_id=?", Integer.class, submission));
            jdbcTemplate.execute("DROP TRIGGER wrong_book_test_skip_archive ON wrong_question");
            mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homework, submission)
                            .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON).content(grade))
                    .andExpect(status().isOk());
            assertEquals(2, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM wrong_question WHERE submission_id=?", Integer.class, submission));
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS wrong_book_test_skip_archive ON wrong_question");
            jdbcTemplate.execute("DROP FUNCTION IF EXISTS wrong_book_test_skip_archive()");
            removeTestTenant(tenant);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentGradingAndSameReviewRequestProduceSingleRecords() throws Exception {
        // Workers must read committed data using their own transactions. Use a dedicated test tenant.
        String tenantCode = "wb-concurrent-" + UUID.randomUUID().toString().substring(0, 8);
        long tenant = jdbcTemplate.queryForObject(
                "INSERT INTO sys_tenant (tenant_code, tenant_name, plan_code, status) "
                        + "VALUES (?, '错题并发测试租户', 'FREE', 1) RETURNING id", Long.class, tenantCode);
        try {
            createUser(tenant, "wb_admin", STUDENT_PASSWORD, "TENANT_ADMIN");
            long studentUser = createUser(tenant, "wb_student", STUDENT_PASSWORD, "STUDENT");
            String admin = login(tenantCode, "wb_admin", STUDENT_PASSWORD);
            String studentToken = login(tenantCode, "wb_student", STUDENT_PASSWORD);
            createStudentProfile(admin, "WB-STU", "并发测试学生", studentUser);
            long subject = createSubject(admin, "WB-CONC", "并发测试科目", "JUNIOR", 7, 9);
            long point = createPoint(admin, subject, null, "WB-CONC-KP", "知识点", 7, 9);
            long question = createPublishedSingleChoice(admin, subject, point, "WB-CONC-Q", "并发题");
            long homework = createHomeworkDraft(admin, subject, "WB-CONC-HW", "并发作业", futureDue(),
                    questionItems(question, 10)).path("id").asLong();
            publishHomework(admin, homework);
            MvcResult submitted = mockMvc.perform(post("/api/student/homeworks/{id}/submit", homework)
                            .header(HttpHeaders.AUTHORIZATION, bearer(studentToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("answers", studentAnswers(question, "A")))))
                    .andExpect(status().isOk()).andReturn();
            long submission = readData(submitted).path("submission").path("id").asLong();
            String grade = objectMapper.writeValueAsString(Map.of("answers",
                    List.of(Map.of("questionId", question, "score", 0))));
            List<MvcResult> grades = concurrentRequests(() -> mockMvc.perform(
                            post("/api/homeworks/{id}/submissions/{sid}/grade", homework, submission)
                                    .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                                    .contentType(MediaType.APPLICATION_JSON).content(grade))
                    .andReturn());
            assertEquals(List.of(200, 409), grades.stream().map(result -> result.getResponse().getStatus()).sorted().toList());
            assertEquals(1, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM wrong_question WHERE submission_id=?", Integer.class, submission));
            long wrongId = jdbcTemplate.queryForObject(
                    "SELECT id FROM wrong_question WHERE submission_id=?", Long.class, submission);
            String review = objectMapper.writeValueAsString(Map.of("requestId", UUID.randomUUID().toString(),
                    "note", "并发复习", "masteryStatus", "MASTERED"));
            List<MvcResult> reviews = concurrentRequests(() -> mockMvc.perform(post(MINE + "/{id}/reviews", wrongId)
                            .header(HttpHeaders.AUTHORIZATION, bearer(studentToken))
                            .contentType(MediaType.APPLICATION_JSON).content(review))
                    .andReturn());
            assertEquals(List.of(200, 200), reviews.stream().map(result -> result.getResponse().getStatus()).toList());
            assertEquals(readData(reviews.get(0)), readData(reviews.get(1)));
            assertEquals(1, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM wrong_question_review WHERE wrong_question_id=?", Integer.class, wrongId));
        } finally {
            removeTestTenant(tenant);
        }
    }

    private void removeTestTenant(long tenant) {
        // All data belong to a dedicated tenant created by the test. Remove in FK order.
        for (String table : List.of("wrong_question_review", "wrong_question", "homework_submission_answer",
                "homework_submission", "homework_question", "homework", "question_knowledge_point",
                "question_option", "question_answer", "question_version", "question", "knowledge_point",
                "subject", "student", "sys_user")) {
            jdbcTemplate.update("DELETE FROM " + table + " WHERE tenant_id=?", tenant);
        }
        jdbcTemplate.update("DELETE FROM sys_tenant WHERE id=?", tenant);
    }

    private List<MvcResult> concurrentRequests(Callable<MvcResult> request) throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            Callable<MvcResult> worker = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("并发测试启动超时");
                }
                return request.call();
            };
            var first = executor.submit(worker);
            var second = executor.submit(worker);
            try {
                if (!ready.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("并发测试线程未就绪");
                }
                start.countDown();
                return List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            } finally {
                start.countDown();
                first.cancel(true);
                second.cancel(true);
            }
        }
    }

    @Test
    void archiveAllLossesAndPreserveOriginalVersionWithPrivateIdempotentReviews() throws Exception {
        String admin = demoAdminToken();
        long subject = createSubject(admin, "WB-MATH", "数学", "JUNIOR", 7, 9);
        long point = createPoint(admin, subject, null, "WB-KP", "方程", 7, 9);
        List<Long> points = List.of(point);
        List<Map<String, Object>> questions = List.of(
                singleChoicePayload(subject, "WB-SINGLE", points, "历史单选题"),
                multipleChoicePayload(subject, "WB-MULTI", points, "历史多选题"),
                trueFalsePayload(subject, "WB-TF", points, "历史判断题"),
                fillBlankPayload(subject, "WB-FILL", points, "历史填空题"),
                shortAnswerPayload(subject, "WB-SHORT", points, "历史解答题"));
        long[] ids = new long[questions.size()];
        for (int i = 0; i < questions.size(); i++) {
            ids[i] = createQuestion(admin, questions.get(i));
            publishQuestion(admin, ids[i]);
        }
        BoundStudent student = createBoundStudent(admin, "wb_student", "WB-STUDENT", "错题学生");
        BoundStudent other = createBoundStudent(admin, "wb_other", "WB-OTHER", "同租户学生");
        long homework = createHomeworkDraft(admin, subject, "HW-WB", "错题归档作业", futureDue(),
                questionItems(ids[0], 10, ids[1], 10, ids[2], 10, ids[3], 10, ids[4], 10))
                .path("id").asLong();
        publishHomework(admin, homework);

        MvcResult submitted = mockMvc.perform(post("/api/student/homeworks/{id}/submit", homework)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("answers",
                                studentAnswers(ids[0], "A", ids[1], "A", ids[2], "true", ids[4], "作答")))))
                .andExpect(status().isOk()).andReturn();
        long submission = readData(submitted).path("submission").path("id").asLong();
        mockMvc.perform(get(MINE).header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        String grades = objectMapper.writeValueAsString(Map.of("answers", List.of(
                Map.of("questionId", ids[0], "score", 0, "comment", "原批注"),
                Map.of("questionId", ids[1], "score", 4),
                Map.of("questionId", ids[2], "score", 10),
                Map.of("questionId", ids[3], "score", 0),
                Map.of("questionId", ids[4], "score", 6))));
        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homework, submission)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(grades))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalScore").value(20));
        assertEquals(4, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM wrong_question WHERE submission_id = ?", Integer.class, submission));
        assertEquals(4, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM wrong_question w JOIN homework_submission s ON s.id=w.submission_id "
                        + "WHERE s.id=? AND w.graded_at=s.graded_at", Integer.class, submission));

        mockMvc.perform(post("/api/homeworks/{id}/submissions/{sid}/grade", homework, submission)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(grades))
                .andExpect(status().isConflict());
        mockMvc.perform(get(MINE)
                        .param("studentId", String.valueOf(other.studentId()))
                        .param("subjectId", String.valueOf(subject))
                        .param("knowledgePointId", String.valueOf(point))
                        .param("masteryStatus", "UNMASTERED")
                        .param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.records.length()").value(1));
        long wrongId = jdbcTemplate.queryForObject(
                "SELECT id FROM wrong_question WHERE submission_id=? AND question_id=?",
                Long.class, submission, ids[0]);
        long originalVersion = jdbcTemplate.queryForObject(
                "SELECT question_version_id FROM wrong_question WHERE id=?", Long.class, wrongId);
        assertEquals("", jdbcTemplate.queryForObject(
                "SELECT answer_content FROM wrong_question WHERE submission_id=? AND question_id=?",
                String.class, submission, ids[3]));

        Map<String, Object> revised = singleChoicePayload(subject, "WB-SINGLE", points, "新版单选题");
        revised.put("options", List.of(option("A", "新版 A", 10), option("B", "新版 B", 20)));
        revised.put("answer", answer(Map.of("correctOptionKeys", List.of("A")), null, "新版解析", null));
        mockMvc.perform(put("/api/questions/{id}", ids[0])
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(revised))).andExpect(status().isOk());
        publishQuestion(admin, ids[0]);
        jdbcTemplate.update("UPDATE knowledge_point SET point_code='WB-KP-NEW', point_name='新版知识点' WHERE id=?", point);
        MvcResult detail = mockMvc.perform(get(MINE + "/{id}", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questionVersionId").value(originalVersion))
                .andExpect(jsonPath("$.data.stem").value("历史单选题"))
                .andExpect(jsonPath("$.data.options.length()").value(4))
                .andExpect(jsonPath("$.data.knowledgePoints[0].pointCode").value("WB-KP"))
                .andExpect(jsonPath("$.data.knowledgePoints[0].pointName").value("方程"))
                .andExpect(jsonPath("$.data.score").value(0))
                .andExpect(jsonPath("$.data.fullScore").value(10))
                .andExpect(jsonPath("$.data.answerContent").value("A"))
                .andExpect(jsonPath("$.data.comment").value("原批注"))
                .andReturn();
        String response = detail.getResponse().getContentAsString();
        for (String forbidden : List.of("referenceAnswer", "answerData", "explanation",
                "scoringRubric", "correctOptionKeys", "isCorrect")) {
            assertFalse(response.contains(forbidden), forbidden);
        }

        String requestId = UUID.randomUUID().toString();
        String review = objectMapper.writeValueAsString(Map.of("requestId", requestId,
                "note", "复习订正", "errorReason", "概念错误", "masteryStatus", "MASTERED"));
        MvcResult first = mockMvc.perform(post(MINE + "/{id}/reviews", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON).content(review))
                .andExpect(status().isOk()).andReturn();
        JsonNode firstReview = readData(first);
        mockMvc.perform(patch(MINE + "/{id}/mastery", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"masteryStatus\":\"UNMASTERED\"}"))
                .andExpect(status().isOk());
        MvcResult replay = mockMvc.perform(post(MINE + "/{id}/reviews", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON).content(review))
                .andExpect(status().isOk()).andReturn();
        assertEquals(firstReview, readData(replay));
        mockMvc.perform(get(MINE + "/{id}", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.masteryStatus").value("UNMASTERED"));
        mockMvc.perform(post(MINE + "/{id}/reviews", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("requestId", requestId,
                                "note", "不同内容", "masteryStatus", "MASTERED"))))
                .andExpect(status().isConflict());

        mockMvc.perform(get(TEACHER + "/{id}/reviews", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].masteryStatus").value("MASTERED"));
        mockMvc.perform(get(MINE).header(HttpHeaders.AUTHORIZATION, bearer(other.token())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get(MINE + "/{id}", wrongId).header(HttpHeaders.AUTHORIZATION, bearer(other.token())))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(MINE + "/{id}/reviews", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(other.token())))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch(MINE + "/{id}/mastery", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(other.token()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"masteryStatus\":\"MASTERED\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(MINE + "/{id}/reviews", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(other.token()))
                        .contentType(MediaType.APPLICATION_JSON).content(review))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(TEACHER).header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isForbidden());
        long secondTenant = createSecondTenantAccount();
        String secondAdmin = login("tenant-b", "admin_b", "TenantB@123456");
        mockMvc.perform(get(TEACHER).header(HttpHeaders.AUTHORIZATION, bearer(secondAdmin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get(TEACHER + "/{id}/reviews", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(secondAdmin)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(TEACHER + "/{id}", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(secondAdmin)))
                .andExpect(status().isNotFound());
        long secondUser = createUser(secondTenant, "wb_cross", STUDENT_PASSWORD, "STUDENT");
        createStudentProfile(secondAdmin, "WB-CROSS", "跨租户学生", secondUser);
        String crossStudent = login("tenant-b", "wb_cross", STUDENT_PASSWORD);
        mockMvc.perform(get(MINE + "/{id}", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(crossStudent)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(MINE + "/{id}/reviews", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(crossStudent)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(MINE + "/{id}/reviews", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(crossStudent))
                        .contentType(MediaType.APPLICATION_JSON).content(review))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch(MINE + "/{id}/mastery", wrongId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(crossStudent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"masteryStatus\":\"MASTERED\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/students/{id}", other.studentId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(student.token()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("studentNo", "WB-OTHER",
                                "name", "同租户学生", "userId", student.userId()))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, bearer(student.token())))
                .andExpect(status().isForbidden());
        String unbound = createDemoUserToken("wb_unbound", "STUDENT");
        mockMvc.perform(get(MINE).header(HttpHeaders.AUTHORIZATION, bearer(unbound)))
                .andExpect(status().isForbidden());
    }
}
