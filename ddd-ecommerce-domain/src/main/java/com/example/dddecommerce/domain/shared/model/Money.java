package com.example.dddecommerce.domain.shared.model;

import com.example.dddecommerce.domain.shared.DomainException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * 金额值对象（Value Object）—— 共享内核的一部分。
 *
 * DDD 要点：
 * 1. 值对象【没有标识、不可变、按属性值判等】，金额=数值+币种；
 * 2. 用 BigDecimal 而不是 double 表达金额，规范化保留两位小数，
 *    保证 "10.00" 与 "10.0" 相等；
 * 3. 所有运算返回新实例，绝不修改自身。
 */
public record Money(BigDecimal amount) {

    public Money {
        Objects.requireNonNull(amount, "金额不能为空");
        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new DomainException("金额不能为负数: " + amount);
        }
        // 紧凑构造器：规范化小数位，保证按值判等的正确性
        amount = amount.setScale(2, RoundingMode.HALF_UP);
    }

    public static Money of(BigDecimal amount) {
        return new Money(amount);
    }

    public static Money ofYuan(String yuan) {
        return new Money(new BigDecimal(yuan));
    }

    public static Money zero() {
        return new Money(BigDecimal.ZERO);
    }

    public Money add(Money other) {
        return new Money(amount.add(other.amount));
    }

    public Money subtract(Money other) {
        return new Money(amount.subtract(other.amount));
    }

    public Money multiply(int times) {
        return new Money(amount.multiply(BigDecimal.valueOf(times)));
    }

    public boolean isGreaterThan(Money other) {
        return amount.compareTo(other.amount) > 0;
    }

    public boolean isPositive() {
        return amount.compareTo(BigDecimal.ZERO) > 0;
    }

    @Override
    public String toString() {
        return "¥" + amount;
    }
}
