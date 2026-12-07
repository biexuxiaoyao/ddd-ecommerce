package com.example.dddecommerce.infrastructure.persistence.po;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "t_checkout_receipt",
        uniqueConstraints = @UniqueConstraint(name = "uk_checkout_buyer_key", columnNames = {"customer_id", "request_key"}))
public class CheckoutReceiptPO {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", length = 64, nullable = false)
    private String customerId;

    @Column(name = "request_key", length = 128, nullable = false)
    private String requestKey;

    @Column(length = 64, nullable = false)
    private String fingerprint;

    @Column(name = "order_id", length = 32, nullable = false)
    private String orderId;
}
