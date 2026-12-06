package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.application.aftersales.AfterSalesAssistant;
import com.example.dddecommerce.application.aftersales.AfterSalesRequest;
import com.example.dddecommerce.domain.aftersales.AfterSalesIntent;
import com.example.dddecommerce.domain.aftersales.AfterSalesSuggestion;
import org.springframework.ai.chat.client.ChatClient;

/** Spring AI 售后分诊适配器：结构化输出 + 白名单意图 + 保守置信度。 */
public class SpringAiAfterSalesAssistant implements AfterSalesAssistant {

    private static final String SYSTEM_PROMPT = """
            你是电商售后客服分诊助手。请阅读客户留言，输出 JSON：
            {"intent": "REFUND|RETURN|LOGISTICS|QUALITY|INVOICE|OTHER",
             "confidence": 0~1,
             "reply": string,
             "escalate": boolean,
             "notes": string[]}
            要求：
            1. 只输出 JSON，不要 Markdown 代码块或解释；
            2. reply 为中文，不超过 300 字，不得承诺退款/赔偿，不得索要验证码或密码；
            3. 无法判断意图时 intent 填 OTHER，并把 escalate 设为 true；
            4. confidence 是你对分类结果的把握程度。
            """;

    private final ChatClient chatClient;
    private final AfterSalesPayloadParser parser;

    public SpringAiAfterSalesAssistant(ChatClient chatClient, AfterSalesPayloadParser parser) {
        this.chatClient = chatClient;
        this.parser = parser;
    }

    @Override
    public AfterSalesSuggestion suggest(AfterSalesRequest request) {
        String userPrompt = """
                订单号：%s
                客户留言：%s
                """.formatted(
                request.orderId() == null ? "未提供" : request.orderId(),
                request.message());
        String raw = chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(userPrompt)
                .call()
                .content();
        return parser.parse(raw);
    }
}
