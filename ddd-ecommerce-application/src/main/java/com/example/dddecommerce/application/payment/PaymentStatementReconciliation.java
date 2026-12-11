package com.example.dddecommerce.application.payment;

import com.example.dddecommerce.domain.shared.DomainException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.stream.Collectors;

import static com.example.dddecommerce.application.payment.PaymentStatementStore.*;

@Service
public class PaymentStatementReconciliation {

    public static final int MAX_LOCAL_ENTRIES = 50_000;

    private final PaymentStatementStore store;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public PaymentStatementReconciliation(PaymentStatementStore store, PlatformTransactionManager manager, Clock clock) {
        this.store = store;
        this.transactions = new TransactionTemplate(manager);
        this.transactions.setPropagationBehaviorName("PROPAGATION_REQUIRES_NEW");
        this.clock = clock;
    }

    public Report reconcile(PaymentStatement statement) {
        if (!statement.date().isBefore(LocalDate.now(clock.withZone(ZoneOffset.UTC)))) {
            throw new DomainException("只能导入已结束的 UTC 账单日");
        }
        String batchId = statement.channel().name() + ":" + statement.date();
        String digest = digest(statement);
        try {
            return transactions.execute(tx -> compare(batchId, statement, digest));
        } catch (DuplicateKeyException failure) {
            // PostgreSQL 唯一键冲突后，需在原事务回滚后才能读取其他进程的结果。
            return store.find(batchId).map(report -> verifyDigest(report, digest)).orElseThrow(() -> failure);
        }
    }

    private Report compare(String id, PaymentStatement statement, String digest) {
        var existing = store.find(id);
        if (existing.isPresent()) {
            return verifyDigest(existing.get(), digest);
        }
        store.insertBatch(id, statement, digest, clock.instant());
        var local = new HashMap<PaymentStatement.Key, Evidence>();
        var entries = store.confirmed(statement);
        if (entries.size() > MAX_LOCAL_ENTRIES) {
            throw new DomainException("本地候选流水超过单次核对上限");
        }
        entries.forEach(row -> local.put(row.key(), row.evidence()));

        var differences = new ArrayList<Difference>();
        int matched = 0;
        for (var row : statement.entries()) {
            var observed = new Evidence(row.paymentNo(), row.transactionNo(), row.money(), row.occurredAt());
            var expected = local.remove(row.key());
            if (expected == null) {
                differences.add(new Difference(row.key(), Issue.CHANNEL_ONLY, null, observed));
            } else if (matches(expected, observed)) {
                matched++;
            } else {
                differences.add(new Difference(row.key(), Issue.DETAILS_MISMATCH, expected, observed));
            }
        }
        local.forEach((key, expected) -> {
            if (expected.occurredAt().atOffset(ZoneOffset.UTC).toLocalDate().equals(statement.date())) {
                differences.add(new Difference(key, Issue.LOCAL_ONLY, expected, null));
            }
        });
        store.saveDifferences(id, differences);
        store.finish(id, matched, differences.size());
        return new Report(id, digest, statement.entries().size(), matched, differences.size());
    }

    private boolean matches(Evidence expected, Evidence observed) {
        return expected.paymentNo().equals(observed.paymentNo())
                && expected.transactionNo().equals(observed.transactionNo())
                && expected.amount().equals(observed.amount());
    }

    private Report verifyDigest(Report report, String digest) {
        if (!report.digest().equals(digest)) {
            throw new DomainException("同一渠道和日期已经导入另一份账单");
        }
        return report;
    }

    private String digest(PaymentStatement statement) {
        var canonical = statement.entries().stream()
                .sorted(Comparator.comparing(PaymentStatement.Row::kind).thenComparing(PaymentStatement.Row::referenceNo))
                .map(row -> String.join(",", row.kind().name(), row.referenceNo(), row.paymentNo(), row.transactionNo(),
                        row.currency(), Long.toString(row.money().minorUnits()), row.occurredAt().toString()))
                .collect(Collectors.joining("\n"));
        try {
            var hash = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("缺少 SHA-256", e);
        }
    }
}
