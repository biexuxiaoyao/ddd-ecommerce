package com.example.dddecommerce.infrastructure.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 接入配置。
 *
 * @param provider      mock（默认，无需密钥）或 spring-ai
 * @param model         模型名（同时用于真实调用与审计留痕）
 * @param apiKey        Spring AI 调用的 API Key（仅 spring-ai 模式必填）
 * @param baseUrl       OpenAI 兼容网关地址（DeepSeek/通义等）
 * @param minConfidence 预留的全局置信度阈值（业务阈值仍以领域不变量为准）
 */
@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(String provider, String model, String apiKey,
                           String baseUrl, Double minConfidence) {

    public String providerOrDefault() {
        return provider == null || provider.isBlank() ? "mock" : provider;
    }

    public String modelOrDefault() {
        return model == null || model.isBlank() ? "gpt-4o-mini" : model;
    }

    public String baseUrlOrDefault() {
        return baseUrl == null || baseUrl.isBlank() ? "https://api.openai.com" : baseUrl;
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }
}
