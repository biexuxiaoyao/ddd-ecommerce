package com.example.dddecommerce.infrastructure.ai;

import com.example.dddecommerce.application.aftersales.AfterSalesAssistant;
import com.example.dddecommerce.application.aftersales.AfterSalesRequest;
import com.example.dddecommerce.domain.aftersales.AfterSalesIntent;
import com.example.dddecommerce.domain.aftersales.AfterSalesSuggestion;

import java.util.List;

/** 确定性售后分诊器：按关键词分类，用于无密钥演示与测试。 */
public class MockAfterSalesAssistant implements AfterSalesAssistant {

    @Override
    public AfterSalesSuggestion suggest(AfterSalesRequest request) {
        String message = request.message() == null ? "" : request.message();
        if (containsAny(message, "退款", "退钱")) {
            return new AfterSalesSuggestion(AfterSalesIntent.REFUND, 0.86,
                    "已记录您的退款诉求，客服会核实订单状态后与您联系，请保持电话畅通。",
                    false, List.of());
        }
        if (containsAny(message, "退货", "换货")) {
            return new AfterSalesSuggestion(AfterSalesIntent.RETURN, 0.84,
                    "已收到您的退货需求，客服会与您确认商品状态和退货地址。",
                    false, List.of());
        }
        if (containsAny(message, "物流", "快递", "发货", "到哪")) {
            return new AfterSalesSuggestion(AfterSalesIntent.LOGISTICS, 0.8,
                    "已为您查询物流进度，稍后客服会把最新节点同步给您。",
                    false, List.of());
        }
        if (containsAny(message, "质量", "破损", "坏了", "瑕疵")) {
            return new AfterSalesSuggestion(AfterSalesIntent.QUALITY, 0.82,
                    "非常抱歉给您带来不好的体验，请保留商品与包装，客服会尽快为您核实处理。",
                    false, List.of());
        }
        if (containsAny(message, "发票", "开票")) {
            return new AfterSalesSuggestion(AfterSalesIntent.INVOICE, 0.8,
                    "已记录您的开票需求，客服会核对开票信息后为您处理。",
                    false, List.of());
        }
        return new AfterSalesSuggestion(AfterSalesIntent.OTHER, 0.4,
                "已收到您的问题，正在为您转接人工客服，请稍候。",
                true, List.of("未命中已知意图"));
    }

    private boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
