package com.example.dddecommerce.domain.shared.model;

import com.example.dddecommerce.domain.shared.DomainException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * 金额值对象（Value Object）—— 共享内核的一部分。
 *
 * DDD 要点：
 * 1. 值对象【没有标识、不可变、按属性值判等】，金额=数值+币种；
 * 2. 用 BigDecimal 表达金额，按币种精度精确规范化，
 *    保证 "10.00" 与 "10.0" 相等；
 * 3. 所有运算返回新实例，绝不修改自身。
 */
public record Money(BigDecimal amount, Currency currency) {

    public static final String DEFAULT_CURRENCY = "CNY";
    private static final BigDecimal LIMIT = new BigDecimal("10000000000");

    public Money {
        Objects.requireNonNull(amount, "金额不能为空");
        int digits = currency.getDefaultFractionDigits();
        if (digits < 0 || digits > 4 || amount.signum() < 0 || amount.compareTo(LIMIT) >= 0) {
            throw new DomainException("币种或金额范围不受支持");
        }
        try {
            amount = amount.setScale(digits, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new DomainException("金额超过币种精度");
        }
    }

    public Money(BigDecimal amount) {
        this(amount, Currency.getInstance(DEFAULT_CURRENCY));
    }

    public static Money of(BigDecimal amount) {
        return new Money(amount);
    }

    public static Money of(BigDecimal amount, String currency) {
        return new Money(amount, resolve(currency));
    }

    public static Money fromMinorUnits(long amount, String currency) {
        Currency unit = resolve(currency);
        return new Money(BigDecimal.valueOf(amount, unit.getDefaultFractionDigits()), unit);
    }

    public long minorUnits() {
        return amount.movePointRight(currency.getDefaultFractionDigits()).longValueExact();
    }

    public String currencyCode() {
        return currency.getCurrencyCode();
    }

    private static Currency resolve(String currency) {
        // 同 PaymentChannel：显式判空，不用 catch NPE 兜底
        if (currency == null || currency.isBlank()) {
            throw new DomainException("无效币种");
        }
        try {
            return Currency.getInstance(currency);
        } catch (IllegalArgumentException e) {
            throw new DomainException("无效币种");
        }
    }

    public static Money ofYuan(String yuan) {
        return new Money(new BigDecimal(yuan));
    }

    public static Money zero() {
        return new Money(BigDecimal.ZERO);
    }

    public Money add(Money other) {
        sameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money subtract(Money other) {
        sameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    public Money multiply(int times) {
        return new Money(amount.multiply(BigDecimal.valueOf(times)), currency);
    }

    public boolean isGreaterThan(Money other) {
        sameCurrency(other);
        return amount.compareTo(other.amount) > 0;
    }

    private void sameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new DomainException("金额币种不一致");
        }
    }

    public boolean isPositive() {
        return amount.compareTo(BigDecimal.ZERO) > 0;
    }

    @Override
    public String toString() {
        return (DEFAULT_CURRENCY.equals(currencyCode()) ? "¥" : currencyCode() + " ") + amount;
    }
}
