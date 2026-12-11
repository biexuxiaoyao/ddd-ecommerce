package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.payment.PaymentApplicationService;
import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.model.Money;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.HexFormat;

/** 模拟渠道签名边界，真实渠道应替换为自己的验签及报文适配器。 */
@RestController
@ConditionalOnProperty(name = "app.payment.callback.enabled", havingValue = "true")
class PaymentNotificationController {

    private static final long WINDOW_SECONDS = 300;
    private final PaymentApplicationService payments;
    private final ObjectMapper json;
    private final Clock clock;
    private final String merchant;
    private final SecretKeySpec secret;

    PaymentNotificationController(PaymentApplicationService payments, ObjectMapper json, Clock clock,
                                  @Value("${app.payment.callback.merchant-id}") String merchant,
                                  @Value("${app.payment.callback.secret}") String secret) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32 || merchant.isBlank()) {
            throw new IllegalArgumentException("回调签名密钥至少需要 32 字节，且必须配置商户号");
        }
        this.payments = payments;
        this.json = json;
        this.clock = clock;
        this.merchant = merchant;
        this.secret = new SecretKeySpec(key, "HmacSHA256");
    }

    @PostMapping("/internal/payment-notifications")
    ResponseEntity<ApiResponse<?>> notifyPayment(
            @RequestHeader(value = "X-Payment-Timestamp", required = false) String timestamp,
            @RequestHeader(value = "X-Payment-Signature", required = false) String signature,
            @RequestBody byte[] body) {
        if (body.length > 8192 || !validSignature(timestamp, signature, body)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.fail("回调签名或时间窗无效"));
        }
        PaymentGatewayResponse receipt;
        try {
            var notice = json.readValue(body, Notice.class);
            if (notice == null || !merchant.equals(notice.merchantId()) || !"CAPTURED".equals(notice.status())
                    || notice.paymentNo() == null || !notice.paymentNo().matches("[A-Za-z0-9_-]{1,32}")
                    || notice.transactionNo() == null || !notice.transactionNo().matches("[A-Za-z0-9_-]{1,64}")
                    || notice.amountMinor() == null) {
                return ResponseEntity.badRequest().body(ApiResponse.fail("回调交易字段无效"));
            }
            receipt = PaymentGatewayResponse.success(notice.transactionNo(), notice.paymentNo(),
                    Money.fromMinorUnits(notice.amountMinor().longValueExact(), notice.currency()),
                    PaymentChannel.of(notice.channel()));
        } catch (IOException | DomainException | IllegalArgumentException | ArithmeticException e) {
            return ResponseEntity.badRequest().body(ApiResponse.fail("回调交易字段无效"));
        }
        return ResponseEntity.ok(ApiResponse.ok(payments.confirmChannelNotification(receipt)));
    }

    private boolean validSignature(String timestamp, String signature, byte[] body) {
        if (timestamp == null || signature == null || !timestamp.matches("[0-9]{1,12}") || signature.length() != 64) {
            return false;
        }
        try {
            long sentAt = Long.parseLong(timestamp);
            long now = clock.instant().getEpochSecond();
            if (sentAt < now - WINDOW_SECONDS || sentAt > now + WINDOW_SECONDS) {
                return false;
            }
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(secret);
            mac.update((timestamp + ".").getBytes(StandardCharsets.US_ASCII));
            return MessageDigest.isEqual(mac.doFinal(body), HexFormat.of().parseHex(signature));
        } catch (IllegalArgumentException e) {
            return false;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC 初始化失败", e);
        }
    }

    private record Notice(String merchantId, String paymentNo, String transactionNo,
                          String channel, String currency, BigDecimal amountMinor, String status) {
    }
}
