package com.example.dddecommerce.domain.shared.model;

import com.example.dddecommerce.domain.shared.DomainException;

/**
 * 数量值对象：把"裸 int"提升为有业务语义的领域概念，
 * 让 "quantity <= 0" 这类校验只写一次，并防止 int 到处裸传。
 */
public record Quantity(int value) {

    public Quantity {
        if (value <= 0) {
            throw new DomainException("数量必须为正整数: " + value);
        }
    }

    public Quantity add(Quantity other) {
        return new Quantity(value + other.value);
    }
}
