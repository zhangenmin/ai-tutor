package com.aitutor.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 能力配置，绑定前缀 {@code ai-tutor.ai}。
 * <p>第一阶段仅完成配置模型预留，默认 {@code enabled=false}，应用启动不会发起任何模型调用。
 * {@code apiKey} 只能通过环境变量 {@code AI_API_KEY} 注入，本类不提供包含密钥的 toString 输出。
 */
@ConfigurationProperties(prefix = "ai-tutor.ai")
public class AiProperties {

    /**
     * AI 能力总开关，第二阶段实现模型网关后生效。
     */
    private boolean enabled = false;

    /**
     * 模型供应商标识，例如 openai-compatible、dashscope、deepseek。
     */
    private String provider = "";

    /**
     * 模型服务 Base URL。
     */
    private String baseUrl = "";

    /**
     * 模型服务 API Key（敏感信息，仅从环境变量读取）。
     */
    private String apiKey = "";

    /**
     * 默认模型名称。
     */
    private String model = "";

    /**
     * 单次模型调用超时时间（秒）。
     */
    private int timeoutSeconds = 60;

    /**
     * 默认采样温度。
     */
    private double temperature = 0.7;

    /**
     * @return 是否已具备最小可用配置（开关打开且关键参数非空）；第一阶段恒不参与任何调用
     */
    public boolean isReadyForUse() {
        return enabled
                && provider != null && !provider.isBlank()
                && baseUrl != null && !baseUrl.isBlank()
                && apiKey != null && !apiKey.isBlank()
                && model != null && !model.isBlank();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public double getTemperature() {
        return temperature;
    }

    public void setTemperature(double temperature) {
        this.temperature = temperature;
    }
}
