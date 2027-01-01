package com.aitutor.learning.mapper;

import com.aitutor.learning.entity.Question;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 题目 Mapper，租户隔离由 MyBatis-Plus 租户拦截器自动处理。
 */
public interface QuestionMapper extends BaseMapper<Question> {
}
