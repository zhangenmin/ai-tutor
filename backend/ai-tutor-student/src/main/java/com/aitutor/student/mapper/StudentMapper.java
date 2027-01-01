package com.aitutor.student.mapper;

import com.aitutor.student.entity.Student;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 学生档案 Mapper。所有 SQL 均由 MyBatis-Plus 租户拦截器自动追加 tenant_id 隔离条件。
 */
public interface StudentMapper extends BaseMapper<Student> {
}
