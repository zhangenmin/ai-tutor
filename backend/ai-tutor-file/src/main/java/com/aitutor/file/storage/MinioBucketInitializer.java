package com.aitutor.file.storage;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 应用启动后确保 MinIO 默认存储桶存在。
 * <p>该动作是“尽力而为”的：MinIO 未启动或不可达时只记录告警，不阻断后端启动；
 * 待 MinIO 就绪后重启后端（或后续调用文件接口前）即可自动完成建桶。
 */
@Component
public class MinioBucketInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MinioBucketInitializer.class);

    private final MinioClientFactory clientFactory;

    public MinioBucketInitializer(MinioClientFactory clientFactory) {
        this.clientFactory = clientFactory;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!clientFactory.isConfigured()) {
            log.warn("MinIO 配置不完整，跳过存储桶初始化（文件能力将在完成配置后启用）");
            return;
        }
        String bucket = clientFactory.getBucket();
        try {
            MinioClient client = clientFactory.createClient();
            boolean exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
            if (exists) {
                log.info("MinIO 存储桶已就绪: {}", bucket);
            } else {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                log.info("MinIO 存储桶已创建: {}", bucket);
            }
        } catch (Exception ex) {
            log.warn("MinIO 暂不可用，跳过存储桶初始化（不影响后端启动）: {}", ex.getMessage());
        }
    }
}
