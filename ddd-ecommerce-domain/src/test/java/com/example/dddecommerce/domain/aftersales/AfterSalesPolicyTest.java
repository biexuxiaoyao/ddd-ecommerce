package com.example.dddecommerce.domain.aftersales;

import com.example.dddecommerce.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 售后护栏：低置信度/意图不明必须转人工，越权承诺必须拦截。 */
class AfterSalesPolicyTest {

    private final AfterSalesPolicy policy = new AfterSalesPolicy();

    @Test
    void 高置信度且意图明确不强制转人工() {
        AfterSalesSuggestion result = policy.review(new AfterSalesSuggestion(
                AfterSalesIntent.LOGISTICS, 0.9, "已为您查询物流，请稍候。", false, List.of()));

        assertFalse(result.escalate());
        assertEquals(AfterSalesIntent.LOGISTICS, result.intent());
    }

    @Test
    void 低置信度自动转人工并记录原因() {
        AfterSalesSuggestion result = policy.review(new AfterSalesSuggestion(
                AfterSalesIntent.REFUND, 0.5, "已收到您的退款诉求。", false, List.of()));

        assertTrue(result.escalate());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("转人工")));
    }

    @Test
    void 意图为OTHER自动转人工() {
        AfterSalesSuggestion result = policy.review(new AfterSalesSuggestion(
                AfterSalesIntent.OTHER, 0.9, "正在为您转接人工客服。", false, List.of()));

        assertTrue(result.escalate());
    }

    @Test
    void 越权承诺被拦截() {
        AfterSalesSuggestion raw = new AfterSalesSuggestion(
                AfterSalesIntent.REFUND, 0.9, "放心，我们保证退款。", false, List.of());

        assertThrows(DomainException.class, () -> policy.review(raw));
    }

    @Test
    void 超长回复被拦截() {
        AfterSalesSuggestion raw = new AfterSalesSuggestion(
                AfterSalesIntent.OTHER, 0.9, "长".repeat(301), false, List.of());

        assertThrows(DomainException.class, () -> policy.review(raw));
    }
}
