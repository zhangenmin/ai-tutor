package com.aitutor.learning.service;

import com.aitutor.learning.mapper.HomeworkQuestionMapper;
import org.springframework.stereotype.Component;

/**
 * 题目删除前的作业引用检查（{@link QuestionReferenceGuard} 真实实现）。
 * <p>统计当前租户下仍被未删除作业（草稿/已发布/已关闭）关联的题目引用数量；
 * 命中时由 {@link QuestionService} 拒绝删除并返回 409：{@code 题目已被作业引用，无法删除}。
 * 草稿作业删除后引用自动解除。
 */
@Component
public class HomeworkQuestionReferenceGuard implements QuestionReferenceGuard {

    private final HomeworkQuestionMapper homeworkQuestionMapper;

    public HomeworkQuestionReferenceGuard(HomeworkQuestionMapper homeworkQuestionMapper) {
        this.homeworkQuestionMapper = homeworkQuestionMapper;
    }

    @Override
    public String referenceName() {
        return "作业";
    }

    @Override
    public long countReferences(Long tenantId, Long questionId) {
        if (tenantId == null || questionId == null) {
            return 0L;
        }
        return homeworkQuestionMapper.countActiveByQuestionId(tenantId, questionId);
    }
}
