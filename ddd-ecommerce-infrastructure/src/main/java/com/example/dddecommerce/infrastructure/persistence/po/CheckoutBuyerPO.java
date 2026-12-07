package com.example.dddecommerce.infrastructure.persistence.po;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "t_checkout_buyer")
public class CheckoutBuyerPO {

    @Id
    @Column(name = "customer_id", length = 64)
    private String customerId;
}
