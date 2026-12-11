package com.example.paymentprovider;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Set;

@RestController
@RequestMapping("/internal/payments")
class PaymentProviderController {

    private static final Logger log = LoggerFactory.getLogger(PaymentProviderController.class);
    static final Set<String> CHANNELS = Set.of("ALIPAY", "WECHAT_PAY", "UNION_PAY");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("10000000000");

    private final ChannelLedger ledger;
    private final long chargeDelayMs;
    private final long responseDelayMs;
    private final long refundResponseDelayMs;

    PaymentProviderController(
            ChannelLedger ledger,
            @Value("${app.provider.charge-delay-ms:0}") long chargeDelayMs,
            @Value("${app.provider.response-delay-ms:0}") long responseDelayMs,
            @Value("${app.provider.refund-response-delay-ms:0}") long refundResponseDelayMs) {
        this.ledger = ledger;
        this.chargeDelayMs = chargeDelayMs;
        this.responseDelayMs = responseDelayMs;
        this.refundResponseDelayMs = refundResponseDelayMs;
    }

    @PostMapping("/{paymentNo}")
    ChannelResult charge(@PathVariable String paymentNo, @RequestBody ChargeRequest request) {
        verify(paymentNo, request);
        log.info("收到模拟扣款 paymentNo={}", paymentNo);
        pause(chargeDelayMs);
        String transactionNo = ledger.charge(paymentNo, request.amount(), request.channel(), request.currency());
        log.info("模拟扣款已入账 paymentNo={} transactionNo={}", paymentNo, transactionNo);
        pause(responseDelayMs);
        return new ChannelResult(transactionNo, paymentNo, request.amount(), request.currency(), request.channel(), null);
    }

    @GetMapping("/{paymentNo}")
    ChannelResult query(@PathVariable String paymentNo) {
        log.info("查询模拟扣款 paymentNo={}", paymentNo);
        return ledger.find(paymentNo).map(charge -> new ChannelResult(charge.transactionNo(), paymentNo,
                        charge.amount(), charge.currency(), charge.channel(), null))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "未查询到扣款"));
    }

    @PostMapping("/{paymentNo}/refund")
    ChannelResult refund(@PathVariable String paymentNo, @RequestBody ChargeRequest request) {
        verify(paymentNo, request);
        String transactionNo = ledger.refund(paymentNo, request.amount(), request.channel(), request.currency());
        log.info("模拟退款已入账 paymentNo={} transactionNo={}", paymentNo, transactionNo);
        pause(refundResponseDelayMs);
        return new ChannelResult(transactionNo, paymentNo, request.amount(), request.currency(), request.channel(), null);
    }

    @PostMapping("/{paymentNo}/partial-refunds/{refundNo}")
    ChannelResult partialRefund(@PathVariable String paymentNo, @PathVariable String refundNo,
                                @RequestBody ChargeRequest request) {
        verify(paymentNo, request);
        if (!refundNo.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "无效退款号");
        }
        var result = ledger.refundPart(paymentNo, refundNo, request.amount(), request.channel(), request.currency());
        pause(refundResponseDelayMs);
        return partialResult(paymentNo, refundNo, result);
    }

    @GetMapping("/{paymentNo}/partial-refunds/{refundNo}")
    ChannelResult queryPartialRefund(@PathVariable String paymentNo, @PathVariable String refundNo) {
        return ledger.findRefund(paymentNo, refundNo).map(result -> partialResult(paymentNo, refundNo, result))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "未查询到退款"));
    }

    private ChannelResult partialResult(String paymentNo, String refundNo, ChannelLedger.Refund result) {
        return new ChannelResult(result.transactionNo(), paymentNo, result.amount(), result.currency(), result.channel(), refundNo);
    }

    private void verify(String paymentNo, ChargeRequest request) {
        if (!paymentNo.matches("[A-Za-z0-9_-]{1,32}") || request.channel() == null
                || !CHANNELS.contains(request.channel()) || request.amount() == null
                || request.amount().signum() <= 0 || request.amount().compareTo(MAX_AMOUNT) >= 0
                || !hasValidPrecision(request)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "无效的支付号、金额或渠道");
        }
    }

    private boolean hasValidPrecision(ChargeRequest request) {
        try {
            int scale = Currency.getInstance(request.currency()).getDefaultFractionDigits();
            return scale >= 0 && scale <= 4 && request.amount().stripTrailingZeros().scale() <= scale;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void pause(long delayMs) {
        if (delayMs <= 0) {
            return;
        }
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "渠道处理中断", e);
        }
    }

    record ChargeRequest(BigDecimal amount, String channel, String currency) {
        ChargeRequest {
            if (currency == null) {
                currency = "CNY";
            }
        }
    }

    record ChannelResult(String transactionNo, String paymentNo, BigDecimal amount, String currency, String channel, String refundNo) {
    }

}
