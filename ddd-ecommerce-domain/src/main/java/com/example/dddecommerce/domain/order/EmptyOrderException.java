package com.example.dddecommerce.domain.order;

import com.example.dddecommerce.domain.shared.DomainException;

/** 订单不变量被破坏：订单不能没有订单项。 */
public class EmptyOrderException extends DomainException {

    public EmptyOrderException(String message) {
        super(message);
    }
}
