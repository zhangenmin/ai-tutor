package com.aitutor.web.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 文档配置。
 * <p>Swagger UI 地址：{@code /swagger-ui.html}，OpenAPI JSON 地址：{@code /v3/api-docs}。
 * 需要认证的接口通过 {@code @SecurityRequirement(name = "bearerAuth")} 单独声明安全要求，
 * 登录与健康检查等公开接口不显示锁标识。
 */
@Configuration
public class OpenApiConfiguration {

    public static final String BEARER_AUTH_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI aiTutorOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("AI Tutor API")
                        .version("1.0.0")
                        .description("AI 私人家教系统后端接口文档（第二阶段：认证、学生档案、科目管理与知识点管理）")
                        .contact(new Contact().name("AI Tutor Team")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("登录接口返回的访问令牌，放在请求头 Authorization: Bearer {token} 中")));
    }
}
