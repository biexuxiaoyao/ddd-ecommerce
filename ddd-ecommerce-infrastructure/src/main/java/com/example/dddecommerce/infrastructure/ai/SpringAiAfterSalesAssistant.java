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
            意图定义：
            - REFUND：明确要求退款/退钱；
            - RETURN：退货或换货；
            - LOGISTICS：物流、快递、发货、配送进度；
            - QUALITY：质量问题、破损、故障；
            - INVOICE：发票、开票；
            - OTHER：以上都不符合，或只有情绪没有明确诉求。

            示例：
            - "快递三天没动了" -> LOGISTICS
            - "耳机坏了，我要退款" -> REFUND（同时提到质量时，以退款诉求为主）
            - "发票怎么开" -> INVOICE
            - "你们这东西真差" -> OTHER

            要求：
            1. 只输出 JSON，不要 Markdown 代码块或解释；
            2. reply 为中文，不超过 300 字，不得承诺退款/赔偿，不得索要验证码或密码；
            3. 除非输入明确给出物流/订单信息，否则不得声称"已查到"具体进度；
            4. 无法判断意图时 intent 填 OTHER，并把 escalate 设为 true；
            5. confidence 是你对分类结果的把握程度，不确定就压低。
            """;

    private final ChatClient chatClient;
    private final AfterSalesPayloadParser parser;

    public SpringAiAfterSalesAssistant(ChatClient chatClient, AfterSalesPayloadParser parser) {
        this.chatClient = chatClient;
        this.parser = parser;
    }

    @Override
    public AfterSalesSuggestion suggest(AfterSalesRequest request) {
        // 不用 text block + formatted()：格式串里的换行在 Windows 上是 \n 而非 %n，
        // 会被 SpotBugs 判为 VA_FORMAT_STRING_USES_NEWLINE；这里直接用 join，意图也更清楚。
        String userPrompt = String.join("\n",
                "订单号：" + (request.orderId() == null ? "未提供" : request.orderId()),
                "客户留言：" + request.message());
        String raw = chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(userPrompt)
                .call()
                .content();
        return parser.parse(raw);
    }
}
