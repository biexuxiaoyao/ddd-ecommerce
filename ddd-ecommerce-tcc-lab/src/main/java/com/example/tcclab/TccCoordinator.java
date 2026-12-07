package com.example.tcclab;

import com.example.tcclab.TccTransactions.Status;
import com.example.tcclab.TccTransactions.Transaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.OffsetDateTime;
import java.util.UUID;

@Component
@EnableScheduling
@Profile("coordinator & !inventory & !wallet")
class TccCoordinator {

    private static final Logger log = LoggerFactory.getLogger(TccCoordinator.class);

    private final TccTransactions transactions;
    private final RestClient inventory;
    private final RestClient wallet;

    TccCoordinator(TccTransactions transactions, @Value("${app.tcc.inventory-url}") String inventoryUrl,
                   @Value("${app.tcc.wallet-url}") String walletUrl) {
        this.transactions = transactions;
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(500);
        requests.setReadTimeout(1000);
        inventory = RestClient.builder().baseUrl(inventoryUrl).requestFactory(requests).build();
        wallet = RestClient.builder().baseUrl(walletUrl).requestFactory(requests).build();
    }

    @Scheduled(fixedDelayString = "${app.tcc.poll-ms:500}")
    void advancePending() {
        for (var transaction : transactions.dueTransactions()) {
            try {
                switch (transaction.status()) {
                    case TRYING -> runTry(transaction);
                    case CONFIRMING -> finish(transaction, "confirm", Status.CONFIRMED);
                    case CANCELLING -> finish(transaction, "cancel", Status.CANCELLED);
                    default -> { }
                }
            } catch (RuntimeException exception) {
                log.error("TCC 推进失败 transactionId={} status={}", transaction.id(), transaction.status(), exception);
                transactions.retryLater(transaction);
            }
        }
    }

    private void runTry(Transaction transaction) {
        if (tryExpired(transaction)) {
            transactions.advance(transaction, Status.CANCELLING);
            return;
        }
        Result stock = call(inventory, transaction.id(), "try", transaction.stock());
        Result balance = stock == Result.ACCEPTED
                ? call(wallet, transaction.id(), "try", transaction.walletCents()) : stock;
        if (balance == Result.REJECTED || tryExpired(transaction)) {
            transactions.advance(transaction, Status.CANCELLING);
        } else if (balance == Result.ACCEPTED) {
            transactions.advance(transaction, Status.CONFIRMING);
        } else {
            transactions.retryLater(transaction);
        }
    }

    private boolean tryExpired(Transaction transaction) {
        return !OffsetDateTime.now().isBefore(transaction.tryUntil());
    }

    private void finish(Transaction transaction, String phase, Status done) {
        Result stock = call(inventory, transaction.id(), phase, transaction.stock());
        Result balance = call(wallet, transaction.id(), phase, transaction.walletCents());
        if (stock == Result.ACCEPTED && balance == Result.ACCEPTED) {
            transactions.advance(transaction, done);
            return;
        }
        if (stock == Result.REJECTED || balance == Result.REJECTED) {
            log.warn("TCC 分支拒绝已持久化的决策 transactionId={} phase={} inventory={} wallet={}",
                    transaction.id(), phase, stock, balance);
        }
        transactions.retryLater(transaction);
    }

    private Result call(RestClient client, UUID transactionId, String phase, long amount) {
        try {
            client.put().uri("/internal/tcc/{id}/{phase}", transactionId, phase)
                    .contentType(MediaType.APPLICATION_JSON).body(new Amount(amount)).retrieve().toBodilessEntity();
            return Result.ACCEPTED;
        } catch (RestClientResponseException exception) {
            return exception.getStatusCode().value() == 409 ? Result.REJECTED : Result.RETRY;
        } catch (RestClientException exception) {
            log.debug("TCC 分支暂不可达 transactionId={} phase={}", transactionId, phase, exception);
            return Result.RETRY;
        }
    }

    private enum Result { ACCEPTED, REJECTED, RETRY }

    private record Amount(long amount) {
    }
}
