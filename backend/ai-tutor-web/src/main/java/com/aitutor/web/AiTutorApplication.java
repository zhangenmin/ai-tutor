package com.aitutor.web;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * AI 私人家教系统后端启动类（启动模块：ai-tutor-web）。
 * <p>聚合 common / system / student / learning / ai / file 六个模块；
 * 通过统一包扫描装配所有业务组件，并扫描 com.aitutor 下的 @ConfigurationProperties 配置类。
 * <p>后续模块新增 Mapper 时，将其 mapper 包加入下方 {@link MapperScan} 即可。
 */
@SpringBootApplication(scanBasePackages = "com.aitutor")
@ConfigurationPropertiesScan("com.aitutor")
@MapperScan(basePackages = {
        "com.aitutor.system.mapper",
        "com.aitutor.student.mapper",
        "com.aitutor.learning.mapper"
})
public class AiTutorApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiTutorApplication.class, args);
    }
}
