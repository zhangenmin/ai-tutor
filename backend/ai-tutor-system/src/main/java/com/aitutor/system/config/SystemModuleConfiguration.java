package com.aitutor.system.config;

import com.aitutor.common.module.ModuleDescriptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 系统模块装配声明。
 */
@Configuration
public class SystemModuleConfiguration {

    @Bean
    public ModuleDescriptor systemModuleDescriptor() {
        return new ModuleDescriptor("ai-tutor-system", "租户、用户、认证与权限（Spring Security + JWT）");
    }
}
