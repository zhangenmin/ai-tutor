/**
 * 文件模块（ai-tutor-file）。
 *
 * <p>第一阶段提供 MinIO 配置绑定、客户端工厂与启动时的存储桶初始化：
 * <ul>
 *     <li>第二阶段起提供文件上传、下载、预签名 URL 等接口，用于头像、作业图片、学习资料等场景；</li>
 *     <li>所有连接信息与密钥均来自环境变量（MINIO_ENDPOINT / MINIO_ROOT_USER / MINIO_ROOT_PASSWORD 等）；</li>
 *     <li>MinIO 暂不可用不会阻止后端启动，仅记录告警日志。</li>
 * </ul>
 */
package com.aitutor.file;
