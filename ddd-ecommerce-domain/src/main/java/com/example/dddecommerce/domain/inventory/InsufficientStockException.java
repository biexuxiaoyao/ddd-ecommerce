package com.example.dddecommerce.domain.inventory;

import com.example.dddecommerce.domain.shared.DomainException;

/** 库存不足异常。 */
public class InsufficientStockException extends DomainException {

    public InsufficientStockException(String message) {
        super(message);
    }
}
