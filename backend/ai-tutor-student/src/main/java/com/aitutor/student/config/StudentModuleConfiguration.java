package com.aitutor.student.config;

import com.aitutor.common.module.ModuleDescriptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 学生模块装配声明。
 */
@Configuration
public class StudentModuleConfiguration {

    @Bean
    public ModuleDescriptor studentModuleDescriptor() {
        return new ModuleDescriptor("ai-tutor-student", "学生档案基础 CRUD（MyBatis-Plus 租户隔离）");
    }
}
