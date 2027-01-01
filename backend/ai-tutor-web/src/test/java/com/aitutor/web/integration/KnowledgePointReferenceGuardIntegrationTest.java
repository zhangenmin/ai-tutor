package com.aitutor.web.integration;

import com.aitutor.learning.service.KnowledgePointReferenceGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证知识点删除前的业务引用保护扩展点：模拟后续题库模块注册“题目引用”检查，
 * 被题目引用的知识点删除时返回 409 且不会被逻辑删除。
 */
@Transactional
@Import(KnowledgePointReferenceGuardIntegrationTest.QuestionReferenceTestConfig.class)
class KnowledgePointReferenceGuardIntegrationTest extends AbstractLearningIntegrationTest {

    private static final AtomicReference<Long> REFERENCED_POINT_ID = new AtomicReference<>();

    @AfterEach
    void clearReference() {
        REFERENCED_POINT_ID.set(null);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class QuestionReferenceTestConfig {

        @Bean
        KnowledgePointReferenceGuard questionReferenceGuard() {
            return new KnowledgePointReferenceGuard() {
                @Override
                public String referenceName() {
                    return "题目";
                }

                @Override
                public long countReferences(Long tenantId, Long knowledgePointId) {
                    Long referenced = REFERENCED_POINT_ID.get();
                    return referenced != null && referenced.equals(knowledgePointId) ? 2L : 0L;
                }
            };
        }
    }

    @Test
    void deleteShouldBeRejectedWhenKnowledgePointIsReferencedByQuestion() throws Exception {
        String token = demoAdminToken();
        long subjectId = createSubject(token, "MATH", "数学", "JUNIOR", 7, 9);
        long referencedId = createPoint(token, subjectId, null, "KP-REF", "被题目引用", 7, 8);
        long freeId = createPoint(token, subjectId, null, "KP-FREE", "未被引用", 7, 8);

        REFERENCED_POINT_ID.set(referencedId);

        mockMvc.perform(delete("/api/knowledge-points/{id}", referencedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("知识点已被题目引用，无法删除"));

        // 记录仍可读取且 deleted 保持 0
        mockMvc.perform(get("/api/knowledge-points/{id}", referencedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pointCode").value("KP-REF"));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT deleted FROM knowledge_point WHERE id = ?", Integer.class, referencedId));

        // 未被引用的知识点可以正常删除
        mockMvc.perform(delete("/api/knowledge-points/{id}", freeId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM knowledge_point WHERE id = ?", Integer.class, freeId));

        // 移除引用后，原知识点可以删除
        REFERENCED_POINT_ID.set(null);
        mockMvc.perform(delete("/api/knowledge-points/{id}", referencedId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT deleted FROM knowledge_point WHERE id = ?", Integer.class, referencedId));
    }
}
