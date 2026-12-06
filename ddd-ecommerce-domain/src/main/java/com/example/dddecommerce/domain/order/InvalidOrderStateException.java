package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.shared.DomainException;

/** 非法订单状态流转异常（状态机的守卫被触发）。 */
public class InvalidOrderStateException extends DomainException {

    public InvalidOrderStateException(String message) {
        super(message);
    }
}
