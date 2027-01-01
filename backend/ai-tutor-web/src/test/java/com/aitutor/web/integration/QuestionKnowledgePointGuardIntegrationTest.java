package com.aitutor.web.integration;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证题库真实接入 {@code KnowledgePointReferenceGuard}：任意版本（草稿/已发布/已归档）关联知识点时禁止删除知识点，
 * 删除题目（逻辑删除）后关联解除，知识点可正常删除。
 */
@Transactional
class QuestionKnowledgePointGuardIntegrationTest extends AbstractQuestionIntegrationTest {

    @Test
    void knowledgePointDeleteShouldBeProtectedByAllActiveQuestionVersions() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long point1 = createPoint(token, subjectId, null, "KP-1", "有理数", 7, 9);
        long point2 = createPoint(token, subjectId, null, "KP-2", "实数", 7, 9);

        long questionId = createQuestion(token,
                singleChoicePayload(subjectId, "Q-GUARD", List.of(point1), "知识点保护"));

        // 草稿版本引用即阻止删除
        assertKnowledgePointDeleteBlocked(token, point1);
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT deleted FROM knowledge_point WHERE id = ?", Integer.class, point1));

        // 发布 v1 后仍阻止删除
        mockMvc.perform(post("/api/questions/{id}/publish", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        assertKnowledgePointDeleteBlocked(token, point1);

        // 编辑生成 v2 草稿并改关联 point2：v1 仍引用 point1，v2 引用 point2
        Map<String, Object> updatePayload = singleChoicePayload(
                subjectId, "Q-GUARD", List.of(point2), "知识点保护 v2");
        mockMvc.perform(put("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatePayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNo").value(2));
        assertKnowledgePointDeleteBlocked(token, point1);
        assertKnowledgePointDeleteBlocked(token, point2);

        // 发布 v2 后 v1 归档但历史版本仍引用 point1；v2 引用 point2
        mockMvc.perform(post("/api/questions/{id}/publish", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        assertKnowledgePointDeleteBlocked(token, point1);
        assertKnowledgePointDeleteBlocked(token, point2);

        // 归档题目后历史版本仍保留关联，继续阻止删除
        mockMvc.perform(post("/api/questions/{id}/archive", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        assertKnowledgePointDeleteBlocked(token, point1);
        assertKnowledgePointDeleteBlocked(token, point2);

        // 未被引用的知识点可删除（创建后直接删除）
        long freePoint = createPoint(token, subjectId, null, "KP-FREE", "未引用", 7, 9);
        mockMvc.perform(delete("/api/knowledge-points/{id}", freePoint)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        // 逻辑删除题目后关联解除，两个知识点均可删除
        mockMvc.perform(delete("/api/questions/{id}", questionId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/knowledge-points/{id}", point1)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/knowledge-points/{id}", point2)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM knowledge_point WHERE id = ?", Integer.class, point1));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM knowledge_point WHERE id = ?", Integer.class, point2));
    }

    private void assertKnowledgePointDeleteBlocked(String token, long pointId) throws Exception {
        mockMvc.perform(delete("/api/knowledge-points/{id}", pointId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("知识点已被题目引用，无法删除"));
        mockMvc.perform(get("/api/knowledge-points/{id}", pointId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
    }
}
