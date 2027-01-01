package com.aitutor.learning.service;

/**
 * 知识点删除前的引用检查扩展点。
 * <p>当前阶段尚未创建题库表，因此默认没有任何实现；后续题库模块（如题目-知识点关联表）只需注册
 * 一个实现 Bean，{@code KnowledgePointService} 在逻辑删除前会逐一调用并阻止误删。
 * <p>实现类必须按租户查询引用数量，避免跨租户误判。
 */
public interface KnowledgePointReferenceGuard {

    /**
     * @return 引用来源名称，用于拼接 409 错误提示，例如“题目”
     */
    String referenceName();

    /**
     * @param tenantId        当前租户 ID
     * @param knowledgePointId 待删除的知识点 ID
     * @return 仍引用该知识点且未删除的记录数量
     */
    long countReferences(Long tenantId, Long knowledgePointId);
}
