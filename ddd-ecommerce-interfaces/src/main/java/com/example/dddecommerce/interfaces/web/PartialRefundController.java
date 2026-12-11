package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.payment.PartialRefundService;
import com.example.dddecommerce.application.payment.RefundIntent;
import com.example.dddecommerce.domain.shared.DomainException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@Profile("access-control")
@RequestMapping("/api/orders/{orderId}/partial-refunds")
@RequiredArgsConstructor
class PartialRefundController {

    private final PartialRefundService refunds;

    @PostMapping
    ApiResponse<RefundIntent.View> request(@PathVariable String orderId,
                                          @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                          @RequestBody Amount command) {
        long minor;
        try {
            minor = command.amountMinor() == null ? 0 : command.amountMinor().longValueExact();
        } catch (ArithmeticException e) {
            throw new DomainException("最小货币单位金额必须是整数");
        }
        return ApiResponse.ok(refunds.request(orderId, key, minor, command.currency()));
    }

    @GetMapping
    ApiResponse<List<RefundIntent.View>> list(@PathVariable String orderId) {
        return ApiResponse.ok(refunds.list(orderId));
    }

    private record Amount(BigDecimal amountMinor, String currency) {
    }
}
