package com.aitutor.file.storage;

import com.aitutor.file.config.MinioProperties;
import io.minio.MinioClient;
import org.springframework.stereotype.Component;

/**
 * MinIO 客户端工厂。
 * <p>采用延迟创建方式：创建客户端本身不会建立网络连接，MinIO 未启动时也不影响应用启动。
 * 后续文件上传、预签名 URL 等能力统一通过本工厂获取客户端。
 */
@Component
public class MinioClientFactory {

    private final MinioProperties properties;

    public MinioClientFactory(MinioProperties properties) {
        this.properties = properties;
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public String getBucket() {
        return properties.getBucket();
    }

    public long getPresignExpirySeconds() {
        return properties.getPresignExpirySeconds();
    }

    /**
     * 创建 MinIO 客户端。
     *
     * @throws IllegalStateException 当 MinIO 连接配置不完整时
     */
    public MinioClient createClient() {
        if (!properties.isConfigured()) {
            throw new IllegalStateException("MinIO 未配置完整：请设置 MINIO_ENDPOINT、MINIO_ROOT_USER、MINIO_ROOT_PASSWORD、MINIO_BUCKET");
        }
        return MinioClient.builder()
                .endpoint(properties.getEndpoint())
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .build();
    }
}
