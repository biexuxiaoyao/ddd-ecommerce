package com.example.paymentprovider;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

@Service
class ChannelLedger {

    private final JdbcClient jdbc;

    ChannelLedger(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    String charge(String paymentNo, BigDecimal amount, String channel) {
        String transactionNo = "SIM-TXN-" + paymentNo;
        try {
            jdbc.sql("""
                    INSERT INTO channel_payment (payment_no, amount, channel, transaction_no)
                    VALUES (?, ?, ?, ?)
                    """).params(paymentNo, amount, channel, transactionNo).update();
        } catch (DuplicateKeyException alreadyCharged) {
            // 主键保证同一支付号只落一笔交易。重复请求取回原流水并检查业务参数。
            return matchingCharge(paymentNo, amount, channel).transactionNo();
        }
        return transactionNo;
    }

    String refund(String paymentNo, BigDecimal amount, String channel) {
        var charge = matchingCharge(paymentNo, amount, channel);
        String refundNo = "SIM-REFUND-" + charge.transactionNo();
        jdbc.sql("""
                UPDATE channel_payment SET refund_transaction_no = ?
                WHERE payment_no = ? AND refund_transaction_no IS NULL
                """).params(refundNo, paymentNo).update();
        return refundNo;
    }

    Optional<Charge> find(String paymentNo) {
        return jdbc.sql("""
                SELECT amount, channel, transaction_no
                FROM channel_payment WHERE payment_no = ?
                """).param(paymentNo).query((row, i) -> new Charge(
                row.getBigDecimal("amount"), row.getString("channel"), row.getString("transaction_no"))).optional();
    }

    private Charge matchingCharge(String paymentNo, BigDecimal amount, String channel) {
        var charge = find(paymentNo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "支付号不存在"));
        if (charge.amount().compareTo(amount) != 0 || !charge.channel().equals(channel)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "支付号已绑定其他金额或渠道");
        }
        return charge;
    }

    record Charge(BigDecimal amount, String channel, String transactionNo) {
    }
}
