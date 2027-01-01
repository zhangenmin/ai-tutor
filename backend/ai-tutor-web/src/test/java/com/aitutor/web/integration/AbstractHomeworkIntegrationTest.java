package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 作业模块集成测试公共辅助方法。
 */
abstract class AbstractHomeworkIntegrationTest extends AbstractQuestionIntegrationTest {

    protected static final String STUDENT_PASSWORD = "User@123456";

    protected record BoundStudent(long userId, long studentId, String token) {
    }

    protected String futureDue() {
        return OffsetDateTime.now(ZoneOffset.UTC).plusDays(3).withNano(0).toString();
    }

    protected String pastDue() {
        return OffsetDateTime.now(ZoneOffset.UTC).minusHours(1).withNano(0).toString();
    }

    protected Map<String, Object> questionItem(long questionId, int score) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("questionId", questionId);
        item.put("score", score);
        return item;
    }

    protected List<Map<String, Object>> questionItems(Object... questionIdAndScorePairs) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < questionIdAndScorePairs.length; i += 2) {
            items.add(questionItem(((Number) questionIdAndScorePairs[i]).longValue(),
                    ((Number) questionIdAndScorePairs[i + 1]).intValue()));
        }
        return items;
    }

    protected Map<String, Object> homeworkPayload(long subjectId, String code, String title,
                                                  String dueAt, List<Map<String, Object>> questions) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("subjectId", subjectId);
        payload.put("homeworkCode", code);
        payload.put("title", title);
        payload.put("description", "作业说明：" + title);
        payload.put("dueAt", dueAt);
        payload.put("questions", questions);
        return payload;
    }

    protected Map<String, Object> homeworkUpdatePayload(String title, String dueAt,
                                                        List<Map<String, Object>> questions) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", title);
        payload.put("description", "更新后的说明");
        payload.put("dueAt", dueAt);
        payload.put("questions", questions);
        return payload;
    }

    protected void publishQuestion(String token, long questionId) throws Exception {
        mockMvc.perform(post("/api/questions/{id}/publish", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    protected long createPublishedSingleChoice(String token, long subjectId, long pointId,
                                               String code, String stem) throws Exception {
        long questionId = createQuestion(token,
                singleChoicePayload(subjectId, code, List.of(pointId), stem));
        publishQuestion(token, questionId);
        return questionId;
    }

    protected long createPublishedShortAnswer(String token, long subjectId, long pointId,
                                              String code, String stem) throws Exception {
        long questionId = createQuestion(token,
                shortAnswerPayload(subjectId, code, List.of(pointId), stem));
        publishQuestion(token, questionId);
        return questionId;
    }

    protected JsonNode createStudentProfile(String adminToken, String studentNo, String name,
                                            Long userId) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("studentNo", studentNo);
        payload.put("name", name);
        if (userId != null) {
            payload.put("userId", userId);
        }
        MvcResult result = mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return readData(result);
    }

    protected BoundStudent createBoundStudent(String adminToken, String username,
                                              String studentNo, String name) throws Exception {
        long userId = createUser(demoTenantId(), username, STUDENT_PASSWORD, "STUDENT");
        String token = login("demo", username, STUDENT_PASSWORD);
        JsonNode student = createStudentProfile(adminToken, studentNo, name, userId);
        return new BoundStudent(userId, student.path("id").asLong(), token);
    }

    protected JsonNode createHomeworkDraft(String token, long subjectId, String code, String title,
                                           String dueAt, List<Map<String, Object>> questions) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/homeworks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                homeworkPayload(subjectId, code, title, dueAt, questions))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return readData(result);
    }

    protected JsonNode publishHomework(String token, long homeworkId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/homeworks/{id}/publish", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return readData(result);
    }

    protected List<Map<String, Object>> studentAnswers(Object... questionIdAndContentPairs) {
        List<Map<String, Object>> answers = new ArrayList<>();
        for (int i = 0; i < questionIdAndContentPairs.length; i += 2) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("questionId", ((Number) questionIdAndContentPairs[i]).longValue());
            item.put("answerContent", questionIdAndContentPairs[i + 1]);
            answers.add(item);
        }
        return answers;
    }
}
