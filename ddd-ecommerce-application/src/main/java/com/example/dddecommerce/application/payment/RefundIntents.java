package com.example.dddecommerce.application.payment;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RefundIntents {

    void insert(RefundIntent intent, String requestKey);

    Optional<RefundIntent> find(String paymentNo, String requestKey);

    List<RefundIntent> forOrder(String orderId);

    long reservedMinorUnits(String paymentNo);

    List<RefundIntent> due(Instant now);

    boolean claim(String refundNo, String token, Instant now, Instant until);

    boolean finish(String refundNo, String token, String status, String transactionNo, Instant now);

    void issue(String refundNo, String token, String code);
}
