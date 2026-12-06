package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.aftersales.AfterSalesAssistService;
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

    @PostMapping("/suggestions")
    public ApiResponse<AfterSalesSuggestion> suggest(@RequestBody SuggestRequest request) {
        return ApiResponse.ok(afterSalesAssistService.suggest(request.orderId(), request.message()));
    }

    public record SuggestRequest(String orderId, String message) {
    }
}
