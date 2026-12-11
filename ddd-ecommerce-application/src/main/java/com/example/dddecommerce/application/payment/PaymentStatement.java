package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.model.Money;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;

public record PaymentStatement(PaymentChannel channel, LocalDate date, List<Row> entries) {

    public static final int MAX_ENTRIES = 10_000;

    public PaymentStatement {
        if (channel == null || date == null || entries == null || entries.size() > MAX_ENTRIES) {
            throw new DomainException("账单需要渠道、账单日和最多一万笔记录");
        }
        var keys = new HashSet<Key>();
        for (Row row : entries) {
            if (row == null || !row.occurredAt().atOffset(ZoneOffset.UTC).toLocalDate().equals(date)
                    || !keys.add(row.key())) {
                throw new DomainException("账单包含重复流水键或账单日之外的记录");
            }
        }
        entries = List.copyOf(entries);
    }

    public enum Kind {
        CAPTURE, REFUND, PARTIAL_REFUND
    }

    public record Key(Kind kind, String referenceNo) {}

    public record Row(Kind kind, String referenceNo, String paymentNo, String transactionNo,
                      BigDecimal amount, String currency, Instant occurredAt) {

        public Row {
            if (kind == null || !identifier(referenceNo, 32) || !identifier(paymentNo, 32)
                    || !identifier(transactionNo, 64) || amount == null || occurredAt == null
                    || (kind != Kind.PARTIAL_REFUND && !paymentNo.equals(referenceNo))) {
                throw new DomainException("账单流水字段无效");
            }
            if (!Money.of(amount, currency).isPositive()) {
                throw new DomainException("账单金额必须为正数");
            }
        }

        public Key key() {
            return new Key(kind, referenceNo);
        }

        public Money money() {
            return Money.of(amount, currency);
        }

        private static boolean identifier(String value, int maxLength) {
            return value != null && value.length() <= maxLength && value.matches("[A-Za-z0-9_-]+");
        }
    }
}
