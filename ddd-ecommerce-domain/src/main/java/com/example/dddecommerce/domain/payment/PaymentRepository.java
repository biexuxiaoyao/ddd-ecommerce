package com.example.dddecommerce.domain.payment;

import java.util.Optional;

/** 支付单仓储接口。 */
public interface PaymentRepository {

    void save(Payment payment);

    Optional<Payment> find(String paymentNo);

    Optional<Payment> findByOrderId(String orderId);
}
