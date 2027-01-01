package com.aitutor.ai.config;

import com.aitutor.common.module.ModuleDescriptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AI 模块装配声明。
 */
@Configuration
public class AiModuleConfiguration {

    private static final Logger log = LoggerFactory.getLogger(AiModuleConfiguration.class);

    @Bean
    public ModuleDescriptor aiModuleDescriptor(AiProperties properties) {
        // 只输出是否开启与模型供应方，绝不输出 API Key
        log.info("AI 能力配置: enabled={}, provider={}, model={}, readyForUse={}",
                properties.isEnabled(), properties.getProvider(), properties.getModel(), properties.isReadyForUse());
        return new ModuleDescriptor("ai-tutor-ai",
                "AI 能力域（第二阶段起实现）：统一模型接入、智能出题、作业批改、学情分析");
    }
}
