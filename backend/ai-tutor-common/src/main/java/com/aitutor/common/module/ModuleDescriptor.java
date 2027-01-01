package com.aitutor.common.module;

/**
 * 后端模块描述信息。
 * <p>每个业务模块注册一个 Bean，健康检查接口会汇总返回，
 * 用于确认 Maven 模块已正确装配到启动模块中。
 *
 * @param name        模块名（通常与 Maven artifactId 一致）
 * @param description 模块职责说明
 */
public record ModuleDescriptor(String name, String description) {
}
