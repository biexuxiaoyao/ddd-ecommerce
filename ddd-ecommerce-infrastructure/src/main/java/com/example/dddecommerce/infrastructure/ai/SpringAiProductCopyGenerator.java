package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.application.ai.AiOutputInvalidException;
import com.example.dddecommerce.application.ai.AiUnavailableException;
import com.example.dddecommerce.application.copywriting.CopyGenerationRequest;
import com.example.dddecommerce.application.copywriting.GeneratedCopy;
import com.example.dddecommerce.application.copywriting.ProductCopyGenerator;
import org.springframework.ai.chat.client.ChatClient;

/**
 * Spring AI 文案生成适配器（ACL：把外部模型的"自由文本"翻译成内部契约）。
 *
 * 关键取舍：
 * 1. 只依赖 ChatClient 抽象，不绑定 OpenAI——换 DeepSeek/通义只需改配置；
 * 2. 提示词负责"尽量生成对"，解析器与领域规约负责"保证不会错"；
 * 3. 超时/限流/鉴权失败统一抛 {@link AiUnavailableException}，让上层决定降级。
 */
public class SpringAiProductCopyGenerator implements ProductCopyGenerator {

    private static final String SYSTEM_PROMPT = """
            你是一名资深电商文案编辑。请根据商品信息生成中文营销文案。
            硬性要求：
            1. 只输出一个 JSON 对象，不要 Markdown 代码块，不要任何解释文字；
            2. JSON 结构：{"title": string, "description": string, "sellingPoints": string[], "confidence": number}
            3. title 4~60 字；description 20~500 字；sellingPoints 1~5 条，每条不超过 30 字；
            4. 不得出现具体价格、金额、货币符号；
            5. 不得使用"最""第一""顶级""100%""绝对"等绝对化用语；
            6. 不得出现手机号、微信、QQ 等联系方式；
            7. 只能使用输入中出现的商品信息，不得编造版本（如"特别版"）、产地、材质、认证、销量等未提供的信息；
            8. confidence 是你对本次文案质量的估计，范围 0~1。
            """;

    private final ChatClient chatClient;
    private final CopyPayloadParser parser;
    private final String model;

    public SpringAiProductCopyGenerator(ChatClient chatClient, CopyPayloadParser parser, String model) {
        this.chatClient = chatClient;
        this.parser = parser;
        this.model = model;
    }

    @Override
    public GeneratedCopy generate(CopyGenerationRequest request) {
        // 同 SpringAiAfterSalesAssistant：避免 text block + formatted() 的换行告警
        String userPrompt = String.join("\n",
                "商品名称：" + request.productName(),
                "商品描述：" + (request.description() == null ? "无" : request.description()),
                "SKU 规格：" + String.join("、", request.skuSpecs()));
        try {
            String raw = chatClient.prompt()
                    .system(SYSTEM_PROMPT)
                    .user(userPrompt)
                    .call()
                    .content();
            return parser.parse(raw, model);
        } catch (AiOutputInvalidException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new AiUnavailableException("调用文案生成模型失败: " + e.getMessage(), e);
        }
    }
}
