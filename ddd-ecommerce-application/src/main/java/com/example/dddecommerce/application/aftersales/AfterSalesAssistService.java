package com.example.dddecommerce.application.aftersales;

import com.example.dddecommerce.domain.aftersales.AfterSalesPolicy;
import com.example.dddecommerce.domain.aftersales.AfterSalesSuggestion;
import com.example.dddecommerce.domain.shared.DomainException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 售后分诊用例：AI 分类 + 生成建议，护栏收紧后返回客服。
 * 该用例不修改任何聚合，因此不加事务，也不产生领域事件。
 */
@Service
@RequiredArgsConstructor
public class AfterSalesAssistService {

    private final AfterSalesAssistant afterSalesAssistant;
    private final AfterSalesPolicy afterSalesPolicy;

    public AfterSalesSuggestion suggest(String orderId, String message) {
        if (message == null || message.isBlank()) {
            throw new DomainException("客户留言不能为空");
        }
        AfterSalesSuggestion raw = afterSalesAssistant.suggest(
                new AfterSalesRequest(orderId, message, java.util.List.of()));
        return afterSalesPolicy.review(raw);
    }
}
