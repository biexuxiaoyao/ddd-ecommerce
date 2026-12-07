package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.application.observation.TradeMetrics;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentApplicationService {

    private final PaymentTransactions transactions;
    private final PaymentGateway gateway;
    private final TradeMetrics metrics;

    /** 支付资格先提交，渠道调用期间不占用数据库事务。 */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PaymentDTO executePayment(PayOrderCommand command) {
        try {
            var preparation = transactions.prepare(command);
            Payment payment = preparation.payment();
            PaymentDTO result = preparation.shouldCallChannel() ? dispatch(payment) : recover(payment, false);
            metrics.paymentRequest(switch (PaymentStatus.valueOf(result.status())) {
                case SUCCESS -> "succeeded";
                case FAILED -> "failed";
                default -> "pending";
            });
            return result;
        } catch (DomainException exception) {
            metrics.paymentRequest("rejected");
            throw exception;
        } catch (RuntimeException exception) {
            metrics.paymentRequest("error");
            throw exception;
        }
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recoverDuePayments() {
        for (Payment payment : transactions.duePayments()) {
            try {
                var claimed = transactions.claimDispatch(payment);
                if (claimed.shouldCallChannel()) {
                    recover(claimed.payment(), true);
                }
            } catch (RuntimeException exception) {
                log.error("恢复支付失败 orderId={} paymentNo={}", payment.getOrderId(), payment.getId(), exception);
            }
        }
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recoverDueRefunds() {
        for (Payment payment : transactions.dueRefunds()) {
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

    private void refund(Payment payment) {
        var response = gateway.refund(requestFor(payment));
        if (!response.success()) {
            log.warn("渠道退款未完成 orderId={} paymentNo={}", payment.getOrderId(), payment.getId());
            return;
        }
        if (transactions.completeRefund(payment, response.transactionNo())) {
            metrics.refundSucceeded();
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
        var completed = transactions.complete(payment, response);
        Payment result = completed.payment();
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
