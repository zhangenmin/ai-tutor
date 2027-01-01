package com.aitutor.file.config;

import com.aitutor.common.module.ModuleDescriptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 文件模块装配声明。
 */
@Configuration
public class FileModuleConfiguration {

    @Bean
    public ModuleDescriptor fileModuleDescriptor() {
        return new ModuleDescriptor("ai-tutor-file", "文件存储（MinIO）：配置绑定、客户端工厂、存储桶初始化");
    }
}
