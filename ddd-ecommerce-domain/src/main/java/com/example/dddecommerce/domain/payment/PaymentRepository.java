package com.example.dddecommerce.domain.payment;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 支付单仓储接口。 */
public interface PaymentRepository {

    void save(Payment payment);

    Optional<Payment> find(String paymentNo);

    List<Payment> findDispatchDue(PaymentStatus status, Instant now, int limit);

    Optional<Payment> findByOrderIdAndStatus(String orderId, PaymentStatus status);

    Optional<Payment> findRefundByOrderId(String orderId);
}
