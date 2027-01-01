package com.aitutor.file.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * MinIO 对象存储配置，绑定前缀 {@code ai-tutor.file.minio}。
 * <p>密钥仅从环境变量注入，禁止硬编码；本类不提供包含密钥的 toString 输出。
 */
@ConfigurationProperties(prefix = "ai-tutor.file.minio")
public class MinioProperties {

    /**
     * MinIO S3 API 地址，例如 http://localhost:9000。
     */
    private String endpoint = "";

    /**
     * Access Key（来自环境变量 MINIO_ROOT_USER）。
     */
    private String accessKey = "";

    /**
     * Secret Key（来自环境变量 MINIO_ROOT_PASSWORD）。
     */
    private String secretKey = "";

    /**
     * 默认存储桶名称。
     */
    private String bucket = "ai-tutor";

    /**
     * 预签名 URL 默认有效期（秒），为后续私有文件访问预留。
     */
    private long presignExpirySeconds = 3600;

    /**
     * @return endpoint、accessKey、secretKey、bucket 是否均已配置
     */
    public boolean isConfigured() {
        return StringUtils.hasText(endpoint)
                && StringUtils.hasText(accessKey)
                && StringUtils.hasText(secretKey)
                && StringUtils.hasText(bucket);
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getAccessKey() {
        return accessKey;
    }

    public void setAccessKey(String accessKey) {
        this.accessKey = accessKey;
    }

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public String getBucket() {
        return bucket;
    }

    public void setBucket(String bucket) {
        this.bucket = bucket;
    }

    public long getPresignExpirySeconds() {
        return presignExpirySeconds;
    }

    public void setPresignExpirySeconds(long presignExpirySeconds) {
        this.presignExpirySeconds = presignExpirySeconds;
    }
}
