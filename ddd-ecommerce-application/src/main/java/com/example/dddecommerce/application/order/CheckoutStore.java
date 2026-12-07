package com.example.dddecommerce.application.order;

import java.util.Optional;

/** 下单事务所需的买家互斥和请求回执。 */
public interface CheckoutStore {

    record Receipt(String fingerprint, String orderId) {
    }

    void ensureBuyer(String customerId);

    void lockBuyer(String customerId);

    Optional<Receipt> findReceipt(String customerId, String key);

    void saveReceipt(String customerId, String key, Receipt receipt);
}
