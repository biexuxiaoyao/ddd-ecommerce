package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.domain.shared.model.Money;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentStatementStore {

    Optional<Report> find(String batchId);

    void insertBatch(String batchId, PaymentStatement statement, String digest, Instant importedAt);

    List<LocalEntry> confirmed(PaymentStatement statement);

    void saveDifferences(String batchId, List<Difference> differences);

    void finish(String batchId, int matched, int differences);

    record Report(String batchId, String digest, int channelRows, int matched, int differences) {}

    record Evidence(String paymentNo, String transactionNo, Money amount, Instant occurredAt) {}

    record LocalEntry(PaymentStatement.Key key, Evidence evidence) {}

    record Difference(PaymentStatement.Key key, Issue issue, Evidence local, Evidence channel) {}

    enum Issue {
        CHANNEL_ONLY, LOCAL_ONLY, DETAILS_MISMATCH
    }
}
