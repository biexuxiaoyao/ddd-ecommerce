package com.example.concurrencylab;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.StaleObjectStateException;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class OptimisticStockLabTest {

    private static SessionFactory sessions;

    @BeforeAll
    static void openDatabase() {
        sessions = new Configuration()
                .addAnnotatedClass(VersionedStock.class)
                .setProperty("jakarta.persistence.jdbc.url", "jdbc:h2:mem:optimistic-stock-lab")
                .setProperty("jakarta.persistence.jdbc.user", "sa")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.show_sql", "true")
                .buildSessionFactory();
    }

    @AfterAll
    static void closeDatabase() {
        sessions.close();
    }

    @Test
    void 两个事务读取同一版本时一次成功一次冲突() throws Exception {
        assertThat(race("no-retry", 2, false)).isEqualTo(new ReservationResult(1, 1, 1, 1));
    }

    @Test
    void 冲突后重新读取_有货时可补扣而无货时拒绝() throws Exception {
        assertThat(race("retry", 2, true)).isEqualTo(new ReservationResult(2, 1, 0, 2));
        assertThat(race("last-item", 1, true)).isEqualTo(new ReservationResult(1, 1, 0, 1));
    }

    private ReservationResult race(String sku, int quantity, boolean retry) throws Exception {
        transaction(session -> {
            session.persist(new VersionedStock(sku, quantity));
            return null;
        });
        var reads = new CyclicBarrier(2);
        var conflicts = new AtomicInteger();
        var workers = Executors.newFixedThreadPool(2);
        try {
            var first = workers.submit(() -> reserve(sku, reads, retry, conflicts));
            var second = workers.submit(() -> reserve(sku, reads, retry, conflicts));
            int success = (first.get(10, TimeUnit.SECONDS) ? 1 : 0) + (second.get(10, TimeUnit.SECONDS) ? 1 : 0);
            return transaction(session -> {
                var current = session.find(VersionedStock.class, sku);
                return new ReservationResult(success, conflicts.get(), current.available, current.version);
            });
        } finally {
            workers.shutdownNow();
        }
    }

    private boolean reserve(String sku, CyclicBarrier reads, boolean retry, AtomicInteger conflicts) {
        try {
            return reserveInNewTransaction(sku, reads);
        } catch (OptimisticLockException | StaleObjectStateException conflict) {
            conflicts.incrementAndGet();
            return retry && reserveInNewTransaction(sku, null);
        }
    }

    private boolean reserveInNewTransaction(String sku, CyclicBarrier reads) {
        return transaction(session -> {
            var stock = session.find(VersionedStock.class, sku);
            if (reads != null) {
                try {
                    reads.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
            if (stock.available == 0) {
                return false;
            }
            stock.available--;
            return true;
        });
    }

    private <T> T transaction(Function<Session, T> work) {
        try (var session = sessions.openSession()) {
            var transaction = session.beginTransaction();
            try {
                T result = work.apply(session);
                session.flush();
                transaction.commit();
                return result;
            } catch (RuntimeException | Error failure) {
                if (transaction.isActive()) {
                    transaction.rollback();
                }
                throw failure;
            }
        }
    }

    private record ReservationResult(int committed, int conflicts, int available, long version) {
    }

    @Entity
    @Table(name = "versioned_stock_lab")
    static class VersionedStock {

        @Id
        private String sku;
        @Version
        private long version;
        private int available;

        protected VersionedStock() {
        }

        VersionedStock(String sku, int available) {
            this.sku = sku;
            this.available = available;
        }
    }
}
