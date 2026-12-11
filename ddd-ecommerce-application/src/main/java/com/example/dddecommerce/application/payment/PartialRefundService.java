package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.application.access.CommerceAccess;
import com.example.dddecommerce.application.observation.TradeTrace;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.order.OrderRepository;
import com.example.dddecommerce.domain.order.OrderStatus;
import com.example.dddecommerce.domain.payment.PaymentRepository;
import com.example.dddecommerce.domain.payment.PaymentStatus;
import com.example.dddecommerce.domain.payment.gateway.PaymentGateway;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayRequest;
import com.example.dddecommerce.domain.payment.gateway.PaymentResultUnknownException;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.ResourceNotFoundException;
import com.example.dddecommerce.domain.shared.model.Money;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PartialRefundService {

    private static final Duration LEASE = Duration.ofSeconds(30);
    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final RefundIntents refunds;
    private final CommerceAccess access;
    private final PaymentGateway gateway;
    private final Clock clock;

    @Transactional
    public RefundIntent.View request(String orderId, String key, long amountMinor, String currency) {
        var order = orders.findForUpdate(OrderId.of(orderId))
                .orElseThrow(() -> new ResourceNotFoundException("订单不存在"));
        access.requireSeller(order.getSellerId());
        if (order.getStatus() != OrderStatus.SHIPPED && order.getStatus() != OrderStatus.COMPLETED) {
            throw new DomainException("履约售后退款适用于已发货或已签收订单");
        }
        if (key == null || key.isBlank() || key.length() > 128 || amountMinor <= 0) {
            throw new DomainException("需要退款幂等键和正数的最小货币单位金额");
        }
        var payment = payments.findByOrderIdAndStatus(orderId, PaymentStatus.SUCCESS)
                .orElseThrow(() -> new DomainException("订单没有已确认的实收记录"));
        var amount = Money.fromMinorUnits(amountMinor, currency);
        if (!amount.currency().equals(payment.getAmount().currency())) {
            throw new DomainException("退款必须沿用原支付币种");
        }
        var existing = refunds.find(payment.getId(), key);
        if (existing.isPresent()) {
            var intent = existing.orElseThrow();
            if (!intent.amount().equals(amount)) {
                throw new DomainException("同一退款幂等键的金额不一致");
            }
            return intent.view();
        }
        long remaining = payment.getAmount().minorUnits() - refunds.reservedMinorUnits(payment.getId());
        if (amountMinor > remaining) {
            throw new DomainException("退款金额超过可退余额");
        }
        var intent = new RefundIntent("REF-" + UUID.randomUUID().toString().replace("-", "").substring(0, 28),
                payment.getId(), orderId, amountMinor, currency, "PENDING", clock.instant(), null, null,
                TradeTrace.current());
        refunds.insert(intent, key);
        return intent.view();
    }

    @Transactional(readOnly = true)
    public List<RefundIntent.View> list(String orderId) {
        var order = orders.find(OrderId.of(orderId)).orElseThrow(() -> new ResourceNotFoundException("订单不存在"));
        access.requireBuyer(order.getCustomerId());
        return refunds.forOrder(orderId).stream().map(RefundIntent::view).toList();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recover() {
        for (var intent : refunds.due(clock.instant())) {
            String token = UUID.randomUUID().toString();
            var now = clock.instant();
            if (refunds.claim(intent.refundNo(), token, now, now.plus(LEASE))) {
                dispatch(intent, token);
            }
        }
    }

    private void dispatch(RefundIntent intent, String token) {
        try (var ignored = TradeTrace.open(intent.traceId())) {
            try {
                var payment = payments.find(intent.paymentNo()).orElseThrow();
                var request = new PaymentGatewayRequest(payment.getId(), intent.amount(), payment.getChannel(), "售后退款");
                var observed = gateway.queryRefund(request, intent.refundNo());
                if (observed.isEmpty() && intent.lastIssue() != null) {
                    return;
                }
                var result = observed.orElseGet(() -> gateway.refundPart(request, intent.refundNo()));
                if (result.confirms(payment.getId(), intent.amount(), payment.getChannel())) {
                    if (refunds.finish(intent.refundNo(), token, "SUCCEEDED", result.transactionNo(), clock.instant())) {
                        log.info("部分退款已确认 refundNo={} paymentNo={}", intent.refundNo(), intent.paymentNo());
                    }
                } else if (!result.success() && intent.lastIssue() == null) {
                    refunds.finish(intent.refundNo(), token, "FAILED", null, clock.instant());
                } else {
                    refunds.issue(intent.refundNo(), token, "RECEIPT_MISMATCH");
                }
            } catch (PaymentResultUnknownException e) {
                log.warn("部分退款结果待确认 refundNo={}", intent.refundNo());
            } catch (RuntimeException e) {
                log.error("部分退款恢复失败 refundNo={}", intent.refundNo(), e);
            }
        }
    }
}
