package com.aitutor.learning.mapper;

import com.aitutor.learning.entity.Subject;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 科目 Mapper。所有 SQL 均由 MyBatis-Plus 租户拦截器自动追加 tenant_id 隔离条件。
 */
public interface SubjectMapper extends BaseMapper<Subject> {
}
