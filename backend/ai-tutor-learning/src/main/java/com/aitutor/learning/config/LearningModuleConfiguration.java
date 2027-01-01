package com.aitutor.learning.config;

import com.aitutor.common.module.ModuleDescriptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 学习业务域模块装配声明。
 * <p>后续阶段在此模块内新增 Controller / Service / Mapper 后，只需将 Mapper 包加入启动类的
 * {@code @MapperScan}，其余组件会被 {@code com.aitutor} 包扫描自动装配。
 */
@Configuration
public class LearningModuleConfiguration {

    @Bean
    public ModuleDescriptor learningModuleDescriptor() {
        return new ModuleDescriptor("ai-tutor-learning",
                "学习业务域：科目管理、知识点树、题库与作业（第二阶段 P0-2/P0-3/P0-4 已接入），后续承载错题本、学习报告");
    }
}
