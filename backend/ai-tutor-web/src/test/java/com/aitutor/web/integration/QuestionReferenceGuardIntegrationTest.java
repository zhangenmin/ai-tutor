package com.aitutor.web.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证真实的作业题目引用保护（HomeworkQuestionReferenceGuard）：
 * 被草稿/已发布/已关闭作业引用的题目不可删除，删除草稿作业后引用解除。
 */
@Transactional
class QuestionReferenceGuardIntegrationTest extends AbstractHomeworkIntegrationTest {

    @Test
    void deleteShouldBeProtectedByRealHomeworkReferences() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long pointId = createPoint(token, subjectId, null, "KP-1", "有理数", 7, 9);
        long questionId = createPublishedSingleChoice(token, subjectId, pointId,
                "Q-HW-REF", "被作业引用的题目");
        long draftOnlyQuestionId = createPublishedSingleChoice(token, subjectId, pointId,
                "Q-HW-REF-2", "仅被草稿引用的题目");

        JsonNode homework = createHomeworkDraft(token, subjectId, "HW-REF-1", "引用保护作业",
                futureDue(), questionItems(questionId, 10));
        long homeworkId = homework.path("id").asLong();

        // 被草稿作业引用时禁止删除题目
        mockMvc.perform(delete("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("题目已被作业引用，无法删除"));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT deleted FROM question WHERE id = ?", Integer.class, questionId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT deleted FROM question_version WHERE question_id = ?", Integer.class, questionId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT deleted FROM homework_question WHERE homework_id = ? AND question_id = ?",
                Integer.class, homeworkId, questionId));

        // 发布与关闭后仍然阻止删除题目，且已发布作业不可删除
        publishHomework(token, homeworkId);
        mockMvc.perform(delete("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("题目已被作业引用，无法删除"));
        mockMvc.perform(post("/api/homeworks/{id}/close", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("题目已被作业引用，无法删除"));
        mockMvc.perform(delete("/api/homeworks/{id}", homeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("只有草稿作业可以删除，已发布作业请关闭"));

        // 删除引用了另一道题的草稿作业后，该题目引用解除并可正常删除
        JsonNode draftHomework = createHomeworkDraft(token, subjectId, "HW-REF-2", "可删除草稿作业",
                futureDue(), questionItems(draftOnlyQuestionId, 5));
        long draftHomeworkId = draftHomework.path("id").asLong();
        mockMvc.perform(delete("/api/questions/{id}", draftOnlyQuestionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("题目已被作业引用，无法删除"));

        mockMvc.perform(delete("/api/homeworks/{id}", draftHomeworkId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM homework WHERE id = ?", Integer.class, draftHomeworkId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM homework_question WHERE homework_id = ? AND question_id = ?",
                Integer.class, draftHomeworkId, draftOnlyQuestionId));

        // 引用解除后题目可正常删除
        mockMvc.perform(delete("/api/questions/{id}", draftOnlyQuestionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM question WHERE id = ?", Integer.class, draftOnlyQuestionId));
        mockMvc.perform(get("/api/questions/{id}", draftOnlyQuestionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound());
    }
}
