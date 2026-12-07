package com.example.dddecommerce.application.order;

import com.example.dddecommerce.domain.shared.DomainException;

public class CheckoutConflictException extends DomainException {

    public CheckoutConflictException() {
        super("相同的 Idempotency-Key 已用于不同的下单请求");
    }
}
