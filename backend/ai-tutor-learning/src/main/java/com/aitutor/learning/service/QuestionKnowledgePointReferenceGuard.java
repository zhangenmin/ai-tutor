package com.aitutor.learning.service;

import com.aitutor.learning.entity.QuestionKnowledgePoint;
import com.aitutor.learning.mapper.QuestionKnowledgePointMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 知识点删除前的题目引用检查。
 * <p>统计当前租户下仍被未删除题目版本关联的不同题目数量，命中时由
 * {@link KnowledgePointService} 拒绝删除知识点并返回 409：
 * {@code 知识点已被题目引用，无法删除}。
 */
@Component
public class QuestionKnowledgePointReferenceGuard implements KnowledgePointReferenceGuard {

    private final QuestionKnowledgePointMapper questionKnowledgePointMapper;

    public QuestionKnowledgePointReferenceGuard(QuestionKnowledgePointMapper questionKnowledgePointMapper) {
        this.questionKnowledgePointMapper = questionKnowledgePointMapper;
    }

    @Override
    public String referenceName() {
        return "题目";
    }

    @Override
    public long countReferences(Long tenantId, Long knowledgePointId) {
        if (tenantId == null || knowledgePointId == null) {
            return 0L;
        }
        List<Object> questionIds = questionKnowledgePointMapper.selectObjs(
                Wrappers.<QuestionKnowledgePoint>query()
                        .select("DISTINCT question_id")
                        .eq("knowledge_point_id", knowledgePointId)
                        .eq("deleted", 0));
        return questionIds == null ? 0L : questionIds.size();
    }
}
