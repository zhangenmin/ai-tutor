package com.aitutor.learning.service;

/**
 * 题目删除前的业务引用保护扩展点。
 * <p>后续作业模块可注册实现 Bean，返回引用该题目的作业题目数量；
 * 删除题目时由 {@link QuestionService} 逐一检查，命中则拒绝删除并返回 409。
 */
public interface QuestionReferenceGuard {

    /**
     * 引用方名称，用于拼接错误提示：{@code 题目已被<名称>引用，无法删除}。
     */
    String referenceName();

    /**
     * 统计指定租户下引用该题目的未删除业务记录数量。
     */
    long countReferences(Long tenantId, Long questionId);
}
