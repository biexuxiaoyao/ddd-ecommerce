package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.application.ai.AiOutputInvalidException;
import com.example.dddecommerce.domain.aftersales.AfterSalesIntent;
import com.example.dddecommerce.domain.aftersales.AfterSalesSuggestion;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 售后分诊解析：意图必须白名单，未知意图保守降级。 */
class AfterSalesPayloadParserTest {

    private final AfterSalesPayloadParser parser = new AfterSalesPayloadParser(new ObjectMapper());

    @Test
    void 解析退款意图() {
        String raw = "{\"intent\":\"REFUND\",\"confidence\":0.88,\"reply\":\"已记录您的退款诉求。\",\"escalate\":false}";

        AfterSalesSuggestion suggestion = parser.parse(raw);

        assertEquals(AfterSalesIntent.REFUND, suggestion.intent());
        assertTrue(suggestion.confidence() > 0.8);
    }

    @Test
    void 未知意图降级为OTHER并压低置信度() {
        String raw = "{\"intent\":\"COMPLAINT\",\"confidence\":0.9,\"reply\":\"已收到您的反馈。\"}";

        AfterSalesSuggestion suggestion = parser.parse(raw);

        assertEquals(AfterSalesIntent.OTHER, suggestion.intent());
        assertTrue(suggestion.confidence() <= 0.3);
    }

    @Test
    void 缺少回复被拒绝() {
        String raw = "{\"intent\":\"REFUND\",\"confidence\":0.9}";
        assertThrows(AiOutputInvalidException.class, () -> parser.parse(raw));
    }

    @Test
    void 非JSON被拒绝() {
        assertThrows(AiOutputInvalidException.class, () -> parser.parse("好的，我来帮您处理。"));
    }
}
