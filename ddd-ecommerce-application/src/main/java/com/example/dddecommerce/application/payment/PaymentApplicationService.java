package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.application.observation.TradeMetrics;
import com.example.dddecommerce.application.observation.TradeTrace;
import com.example.dddecommerce.application.payment.dto.PaymentDTO;
import com.example.dddecommerce.domain.payment.Payment;
import com.example.dddecommerce.domain.payment.PaymentStatus;
import com.example.dddecommerce.domain.payment.gateway.PaymentGateway;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayRequest;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import com.example.dddecommerce.domain.payment.gateway.PaymentResultUnknownException;
import com.example.dddecommerce.domain.shared.DomainException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentApplicationService {

    private final PaymentTransactions transactions;
    private final PaymentGateway gateway;
    private final TradeMetrics metrics;
    private final Clock clock;
    private final PaymentReviews reviews;

    /** 支付资格先提交，渠道调用期间不占用数据库事务。 */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PaymentDTO executePayment(PayOrderCommand command) {
        long started = System.nanoTime();
        String outcome = "error";
        try (var requestTrace = TradeTrace.open(null)) {
            var preparation = transactions.prepare(command);
            Payment payment = preparation.payment();
            if (payment.getPayTraceId() != null && !payment.getPayTraceId().equals(TradeTrace.current())) {
                log.info("复用原支付链路 orderId={} paymentNo={} payTraceId={}",
                        payment.getOrderId(), payment.getId(), payment.getPayTraceId());
            }
            try (var paymentTrace = TradeTrace.open(payment.getPayTraceId())) {
                PaymentDTO result = preparation.shouldCallChannel() ? dispatch(payment) : recover(payment, false);
                outcome = switch (PaymentStatus.valueOf(result.status())) {
                    case SUCCESS -> "succeeded";
                    case FAILED -> "failed";
                    default -> "pending";
                };
                return result;
            }
        } catch (DomainException exception) {
            outcome = "rejected";
            throw exception;
        } finally {
            metrics.paymentRequest(outcome, started);
        }
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recoverDuePayments() {
        for (Payment payment : transactions.duePayments()) {
            try (var ignored = TradeTrace.open(payment.getPayTraceId())) {
                try {
                    var claimed = transactions.claimDispatch(payment);
                    if (claimed.shouldCallChannel()) {
                        log.info("开始恢复支付 orderId={} paymentNo={}", payment.getOrderId(), payment.getId());
                        recover(claimed.payment(), true);
                    }
                } catch (RuntimeException exception) {
                    log.error("恢复支付失败 orderId={} paymentNo={}", payment.getOrderId(), payment.getId(), exception);
                }
            }
        }
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recoverDueRefunds() {
        for (Payment payment : transactions.dueRefunds()) {
            try (var ignored = TradeTrace.open(payment.getRefundTraceId())) {
                try {
                    if (transactions.claimRefund(payment)) {
                        refund(payment);
                    }
                } catch (PaymentResultUnknownException exception) {
                    log.warn("退款结果待确认 orderId={} paymentNo={}", payment.getOrderId(), payment.getId());
                } catch (RuntimeException exception) {
                    log.error("恢复退款失败 orderId={} paymentNo={}", payment.getOrderId(), payment.getId(), exception);
                }
            }
        }
    }

    private void refund(Payment payment) {
        var response = gateway.refund(requestFor(payment));
        if (!response.success()) {
            log.warn("渠道退款未完成 orderId={} paymentNo={}", payment.getOrderId(), payment.getId());
            return;
        }
        if (transactions.completeRefund(payment, response)) {
            metrics.refundSucceeded(payment.getRefundRequestedAt(), clock.instant());
            log.info("退款结果已提交 orderId={} paymentNo={}", payment.getOrderId(), payment.getId());
        }
    }

    private PaymentDTO dispatch(Payment payment) {
        PaymentGatewayResponse response;
        try {
            response = gateway.pay(requestFor(payment));
        } catch (PaymentResultUnknownException exception) {
            log.warn("支付结果待确认 orderId={} paymentNo={}", payment.getOrderId(), payment.getId());
            return PaymentDTO.from(payment);
        }
        return complete(payment, response);
    }

    /** 先查原支付号。无终态时，由持有派发资格的调用方重发同一个支付号。 */
    private PaymentDTO recover(Payment payment, boolean alreadyClaimed) {
        if (payment.getStatus() != PaymentStatus.CREATED) {
            return PaymentDTO.from(payment);
        }
        try {
            var result = gateway.query(requestFor(payment));
            if (result.isPresent()) {
                return complete(payment, result.get());
            }
            if (reviews.isOpen(payment.getId(), "PAYMENT")) {
                return PaymentDTO.from(payment);
            }
            if (alreadyClaimed) {
                return dispatch(payment);
            }
            var claimed = transactions.claimDispatch(payment);
            return claimed.shouldCallChannel() ? dispatch(claimed.payment()) : PaymentDTO.from(claimed.payment());
        } catch (PaymentResultUnknownException exception) {
            return PaymentDTO.from(payment);
        }
    }

    private PaymentDTO complete(Payment payment, PaymentGatewayResponse response) {
        return report(transactions.complete(payment, response));
    }

    public String confirmChannelNotification(PaymentGatewayResponse receipt) {
        var completed = transactions.confirmNotification(receipt);
        try (var ignored = TradeTrace.open(completed.payment().getPayTraceId())) {
            report(completed);
        }
        return completed.reviewRequired() ? "REVIEW_REQUIRED" : "ACCEPTED";
    }

    private PaymentDTO report(PaymentTransactions.Completion completed) {
        Payment result = completed.payment();
        if (completed.reviewRequired()) {
            log.warn("渠道回执与本地支付记录不符，等待对账 orderId={} paymentNo={}", result.getOrderId(), result.getId());
        }
        if (completed.changed()) {
            metrics.payment(result.getStatus() == PaymentStatus.SUCCESS ? "succeeded" : "failed");
            log.info("支付结果已提交 orderId={} paymentNo={} status={}",
                    result.getOrderId(), result.getId(), result.getStatus());
        }
        return PaymentDTO.from(result);
    }

    private PaymentGatewayRequest requestFor(Payment payment) {
        return new PaymentGatewayRequest(payment.getId(), payment.getAmount(),
                payment.getChannel(), "订单-" + payment.getOrderId());
    }
}
