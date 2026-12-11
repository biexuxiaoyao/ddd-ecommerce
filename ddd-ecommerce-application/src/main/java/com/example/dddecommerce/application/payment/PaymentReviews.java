package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.domain.payment.Payment;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;

import java.time.Instant;

public interface PaymentReviews {

    void record(Payment payment, String operation, PaymentGatewayResponse receipt, Instant now);

    boolean isOpen(String paymentNo, String operation);

    void resolve(String paymentNo, String operation, Instant now);
}
