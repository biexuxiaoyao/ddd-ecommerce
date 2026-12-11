package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.payment.PayOrderCommand;
import com.example.dddecommerce.application.payment.PaymentApplicationService;
import com.example.dddecommerce.application.payment.dto.PaymentDTO;
import com.example.dddecommerce.application.protection.TradeAdmission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 支付接口（支付上下文的对外入口）。 */
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentApplicationService paymentApplicationService;

    /** 发起支付：经防腐层调用支付渠道，成功后发布支付成功事件驱动订单流转。 */
    @TradeLimited(TradeAdmission.Route.PAYMENT)
    @PostMapping
    public ApiResponse<PaymentDTO> pay(@RequestBody PayOrderCommand command) {
        return ApiResponse.ok(paymentApplicationService.executePayment(command));
    }
}
