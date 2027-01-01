package com.aitutor.learning.mapper;

import com.aitutor.learning.entity.KnowledgePoint;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 知识点 Mapper。所有 SQL 均由 MyBatis-Plus 租户拦截器自动追加 tenant_id 隔离条件。
 */
public interface KnowledgePointMapper extends BaseMapper<KnowledgePoint> {
}
