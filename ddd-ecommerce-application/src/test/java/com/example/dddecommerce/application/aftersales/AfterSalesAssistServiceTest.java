package com.example.dddecommerce.application.aftersales;

import com.example.dddecommerce.domain.aftersales.AfterSalesIntent;
import com.example.dddecommerce.domain.aftersales.AfterSalesPolicy;
import com.example.dddecommerce.domain.aftersales.AfterSalesSuggestion;
import com.example.dddecommerce.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 售后分诊用例：空留言拒绝；低置信度结果被护栏转人工。 */
class AfterSalesAssistServiceTest {

    @Test
    void 空留言被拒绝() {
        AfterSalesAssistService service = new AfterSalesAssistService(
                request -> new AfterSalesSuggestion(AfterSalesIntent.OTHER, 0.9, "请补充问题。", false, List.of()),
                new AfterSalesPolicy());

        assertThrows(DomainException.class, () -> service.suggest("O1", "  "));
    }

    @Test
    void 低置信度建议被转人工() {
        AfterSalesAssistService service = new AfterSalesAssistService(
                request -> new AfterSalesSuggestion(AfterSalesIntent.REFUND, 0.4,
                        "已记录您的退款诉求。", false, List.of()),
                new AfterSalesPolicy());

        AfterSalesSuggestion result = service.suggest("O1", "我要退款");

        assertTrue(result.escalate());
        assertEquals(AfterSalesIntent.REFUND, result.intent());
    }

    @Test
    void 正常建议原样返回() {
        AfterSalesAssistService service = new AfterSalesAssistService(
                request -> new AfterSalesSuggestion(AfterSalesIntent.LOGISTICS, 0.9,
                        "已为您查询物流，请稍候。", false, List.of()),
                new AfterSalesPolicy());

        AfterSalesSuggestion result = service.suggest("O1", "快递到哪了");

        assertEquals(AfterSalesIntent.LOGISTICS, result.intent());
        assertEquals(false, result.escalate());
    }
}
