package com.example.dddecommerce.infrastructure.repository;

import com.example.dddecommerce.application.order.CheckoutStore;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcCheckoutStore implements CheckoutStore {

    private final JdbcTemplate jdbc;

    @Override
    public void ensureBuyer(String customerId) {
        if (!jdbc.queryForList("SELECT customer_id FROM t_checkout_buyer WHERE customer_id = ?",
                String.class, customerId).isEmpty()) {
            return;
        }
        try {
            jdbc.update("INSERT INTO t_checkout_buyer (customer_id) VALUES (?)", customerId);
        } catch (DuplicateKeyException e) {
            // 并发的第一次下单已为这个买家建立锁定行。
        }
    }

    @Override
    public void lockBuyer(String customerId) {
        jdbc.queryForObject("SELECT customer_id FROM t_checkout_buyer WHERE customer_id = ? FOR UPDATE",
                String.class, customerId);
    }

    @Override
    public Optional<Receipt> findReceipt(String customerId, String key) {
        return jdbc.query("""
                SELECT fingerprint, order_id FROM t_checkout_receipt WHERE customer_id = ? AND request_key = ?
                """, (rs, row) -> new Receipt(rs.getString("fingerprint"), rs.getString("order_id")),
                customerId, key).stream().findFirst();
    }

    @Override
    public void saveReceipt(String customerId, String key, Receipt receipt) {
        jdbc.update("""
                INSERT INTO t_checkout_receipt (customer_id, request_key, fingerprint, order_id) VALUES (?, ?, ?, ?)
                """, customerId, key, receipt.fingerprint(), receipt.orderId());
    }
}
