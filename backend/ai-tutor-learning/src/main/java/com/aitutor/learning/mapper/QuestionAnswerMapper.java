package com.aitutor.learning.mapper;

import com.aitutor.learning.entity.QuestionAnswer;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 题目答案 Mapper。仅教师端服务与发布校验使用，学生端服务禁止注入。
 */
public interface QuestionAnswerMapper extends BaseMapper<QuestionAnswer> {
}
