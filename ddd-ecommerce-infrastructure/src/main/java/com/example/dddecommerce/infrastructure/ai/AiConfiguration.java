package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.application.aftersales.AfterSalesAssistant;
import com.example.dddecommerce.application.copywriting.ProductCopyGenerator;
import com.example.dddecommerce.domain.aftersales.AfterSalesPolicy;
import com.example.dddecommerce.domain.copywriting.CopyDraftRepository;
import com.example.dddecommerce.domain.copywriting.CopyPolicy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.openai.api.ResponseFormat;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AI 适配器装配。
 *
 * 设计取舍：
 * 1. 不依赖 Starter 的自动装配，按需手动构建 ChatClient——
 *    未配置 Key 时应用照常以 mock 模式启动，不会被无关的语音/图像模型拖垮；
 * 2. 只有 provider=spring-ai 才会创建真实 ChatClient Bean，Beans 二选一由容器决定；
 * 3. provider=spring-ai 但 Key 为空时 fail fast，避免"看起来能跑、一调就 401"。
 */
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "app.ai", name = "provider", havingValue = "spring-ai")
    public ChatClient aiChatClient(AiProperties properties) {
        if (!properties.hasApiKey()) {
            throw new IllegalStateException(
                    "app.ai.provider=spring-ai，但 app.ai.api-key 为空；"
                            + "请设置环境变量 SPRING_AI_OPENAI_API_KEY（或改用 app.ai.provider=mock）");
        }
        OpenAiApi openAiApi = OpenAiApi.builder()
                .apiKey(properties.apiKey())
                .baseUrl(properties.baseUrlOrDefault())
                .build();
        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .openAiApi(openAiApi)
                .defaultOptions(OpenAiChatOptions.builder()
                        .model(properties.modelOrDefault())
                        // 强制 JSON 输出：兼容 OpenAI 的网关/Ollama 均支持 json_object
                        .responseFormat(ResponseFormat.builder()
                                .type(ResponseFormat.Type.JSON_OBJECT)
                                .build())
                        .build())
                .build();
        return ChatClient.builder(chatModel).build();
    }

    @Bean
    public CopyPayloadParser copyPayloadParser(ObjectMapper objectMapper) {
        return new CopyPayloadParser(objectMapper);
    }

    @Bean
    public AfterSalesPayloadParser afterSalesPayloadParser(ObjectMapper objectMapper) {
        return new AfterSalesPayloadParser(objectMapper);
    }

    @Bean
    public ProductCopyGenerator productCopyGenerator(ObjectProvider<ChatClient> chatClients,
                                                      AiProperties properties,
                                                      CopyPayloadParser parser) {
        ChatClient chatClient = chatClients.getIfAvailable();
        if (chatClient == null) {
            return new MockProductCopyGenerator();
        }
        return new SpringAiProductCopyGenerator(chatClient, parser, properties.modelOrDefault());
    }

    @Bean
    public AfterSalesAssistant afterSalesAssistant(ObjectProvider<ChatClient> chatClients,
                                                   AfterSalesPayloadParser parser) {
        ChatClient chatClient = chatClients.getIfAvailable();
        if (chatClient == null) {
            return new MockAfterSalesAssistant();
        }
        return new SpringAiAfterSalesAssistant(chatClient, parser);
    }

    @Bean
    public CopyPolicy copyPolicy() {
        return new CopyPolicy();
    }

    @Bean
    public AfterSalesPolicy afterSalesPolicy() {
        return new AfterSalesPolicy();
    }

    @Bean
    public CopyDraftRepository copyDraftRepository() {
        return new InMemoryCopyDraftRepository();
    }
}
