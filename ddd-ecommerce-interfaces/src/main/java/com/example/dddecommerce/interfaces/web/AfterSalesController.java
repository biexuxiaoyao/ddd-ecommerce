package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.access.CommerceAccess;
import com.example.dddecommerce.application.aftersales.AfterSalesAssistService;
import com.example.dddecommerce.application.order.OrderQueryService;
import com.example.dddecommerce.domain.aftersales.AfterSalesSuggestion;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** AI 售后分诊接口：只返回建议，不直接给客户发送消息。 */
@RestController
@RequestMapping("/api/ai/after-sales")
@RequiredArgsConstructor
public class AfterSalesController {

    private final AfterSalesAssistService afterSalesAssistService;
    private final OrderQueryService orders;
    private final CommerceAccess access;

    @PostMapping("/suggestions")
    public ApiResponse<AfterSalesSuggestion> suggest(@RequestBody SuggestRequest request) {
        if (access.enabled()) {
            orders.getOrder(request.orderId());
        }
        return ApiResponse.ok(afterSalesAssistService.suggest(request.orderId(), request.message()));
    }

    public record SuggestRequest(String orderId, String message) {
    }
}
