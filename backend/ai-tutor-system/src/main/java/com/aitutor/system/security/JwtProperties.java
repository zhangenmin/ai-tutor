package com.aitutor.system.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 配置项，绑定前缀 {@code ai-tutor.security.jwt}。
 * <p>密钥只能来自环境变量 {@code JWT_SECRET}，不允许硬编码在源码或配置文件中。
 */
@ConfigurationProperties(prefix = "ai-tutor.security.jwt")
public class JwtProperties {

    /**
     * HMAC 签名密钥（至少 32 字节）。
     */
    private String secret = "";

    /**
     * 签发者标识，解析 Token 时强制校验。
     */
    private String issuer = "ai-tutor";

    /**
     * 令牌有效期（分钟）。
     */
    private long expireMinutes = 120;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public long getExpireMinutes() {
        return expireMinutes;
    }

    public void setExpireMinutes(long expireMinutes) {
        this.expireMinutes = expireMinutes;
    }
}
