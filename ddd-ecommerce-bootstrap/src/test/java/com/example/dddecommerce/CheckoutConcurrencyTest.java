package com.example.dddecommerce;

import com.example.dddecommerce.application.observation.TradeTrace;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.dddecommerce.application.order.CheckoutConflictException;
import com.example.dddecommerce.application.order.OrderApplicationService;
import com.example.dddecommerce.application.order.OrderItemCommand;
import com.example.dddecommerce.application.order.PlaceOrderCommand;
import com.example.dddecommerce.application.payment.PayOrderCommand;
import com.example.dddecommerce.application.payment.PaymentApplicationService;
import com.example.dddecommerce.domain.inventory.InsufficientStockException;
import com.example.dddecommerce.domain.order.InvalidOrderStateException;
import com.example.dddecommerce.domain.order.OrderId;
import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.example.dddecommerce.domain.payment.gateway.PaymentGateway;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayRequest;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import com.example.dddecommerce.domain.payment.gateway.PaymentResultUnknownException;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.model.Money;
import io.micrometer.core.instrument.MeterRegistry;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.postgresql.Driver;
import org.postgresql.PGProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=${ddd.test.jdbc-url:jdbc:h2:mem:checkout-race;DB_CLOSE_DELAY=-1}",
        "spring.datasource.driver-class-name=${ddd.test.jdbc-driver:org.h2.Driver}",
        "spring.datasource.username=${ddd.test.jdbc-user:sa}",
        "spring.datasource.password=${ddd.test.jdbc-password:}",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "app.ai.provider=mock",
        "app.demo.seed=true",
        "app.payment.recovery.enabled=false",
        "app.payment.callback.enabled=true",
        "app.payment.callback.merchant-id=merchant-fixture",
        "app.payment.callback.secret=" + CheckoutConcurrencyTest.CALLBACK_FIXTURE
})
@AutoConfigureMockMvc
@AutoConfigureObservability
@ContextConfiguration(initializers = CheckoutConcurrencyTest.DatabaseGuard.class)
class CheckoutConcurrencyTest {

    static final String CALLBACK_FIXTURE = "fixture-key-only-for-payment-notifications";

    @Autowired
    private OrderApplicationService orders;
    @Autowired
    private PaymentApplicationService payments;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TestGateway gateway;
    @Autowired
    private MockMvc http;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private MeterRegistry metrics;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void resetTransactions() {
        jdbc.update("DELETE FROM t_payment_review");
        jdbc.update("DELETE FROM t_inventory_reservation");
        jdbc.update("DELETE FROM t_order_item");
        jdbc.update("DELETE FROM t_order");
        jdbc.update("DELETE FROM t_payment");
        jdbc.update("DELETE FROM t_checkout_receipt");
        jdbc.update("DELETE FROM t_checkout_buyer");
        jdbc.update("UPDATE t_inventory SET available = 50, locked = 0 WHERE sku_id IN ('S1', 'S2')");
        gateway.reset();
    }

    @Test
    void 同一SKU被八个订单同时抢购_只有一单成功() throws Exception {
        List<Boolean> accepted = race(8, i -> {
            try {
                orders.placeOrder(order("buyer-" + i, new OrderItemCommand("P1", "S1", 50)));
                return true;
            } catch (InsufficientStockException e) {
                return false;
            }
        });

        assertThat(accepted).containsExactlyInAnyOrder(true, false, false, false, false, false, false, false);
        assertThat(stock("S1", "available")).isZero();
        assertThat(stock("S1", "locked")).isEqualTo(50);
        assertThat(count("SELECT count(*) FROM t_order")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM t_inventory_reservation WHERE sku_id = 'S1'")).isEqualTo(1);
    }

    @Test
    void 多SKU订单后项失败_回滚订单和已经预占的库存() {
        jdbc.update("UPDATE t_inventory SET available = 1 WHERE sku_id = 'S2'");
        var command = order("multi", new OrderItemCommand("P1", "S2", 2), new OrderItemCommand("P1", "S1", 3));

        assertThatThrownBy(() -> orders.placeOrder(command, "multi-order"))
                .isInstanceOf(InsufficientStockException.class);
        assertThat(stock("S1", "available")).isEqualTo(50);
        assertThat(stock("S1", "locked")).isZero();
        assertThat(count("SELECT count(*) FROM t_inventory_reservation")).isZero();
        assertThat(count("SELECT count(*) FROM t_order")).isZero();
        assertThat(count("SELECT count(*) FROM t_checkout_receipt")).isZero();
    }

    @Test
    void 拒绝同一订单的重复SKU行() {
        var command = order("duplicate", new OrderItemCommand("P1", "S1", 2),
                new OrderItemCommand("P1", "S1", 3));

        assertThatThrownBy(() -> orders.placeOrder(command))
                .isInstanceOf(DomainException.class).hasMessageContaining("重复的 SKU");
        assertThat(stock("S1", "locked")).isZero();
    }

    @Test
    void 相同请求键的并发重试复用订单_不同请求返回冲突() throws Exception {
        var original = order("idempotent", new OrderItemCommand("P1", "S1", 2));
        List<String> orderIds = race(8, i -> orders.placeOrder(original, "request-1"));

        assertThat(orderIds).containsOnly(orderIds.get(0));
        var changed = order("idempotent", new OrderItemCommand("P1", "S1", 3));
        assertThatThrownBy(() -> orders.placeOrder(changed, "request-1"))
                .isInstanceOf(CheckoutConflictException.class);
        assertThat(count("SELECT count(*) FROM t_order")).isEqualTo(1);
        assertThat(stock("S1", "locked")).isEqualTo(2);
    }

    @Test
    void 同一买家并发下单_待支付订单不超过十笔() throws Exception {
        var command = order("same-buyer", new OrderItemCommand("P1", "S1", 1));
        List<Boolean> accepted = race(12, i -> {
            try {
                orders.placeOrder(command);
                return true;
            } catch (DomainException e) {
                assertThat(e).hasMessageContaining("待支付订单已达上限");
                return false;
            }
        });

        assertThat(accepted.stream().filter(Boolean::booleanValue).count()).isEqualTo(10);
        assertThat(stock("S1", "locked")).isEqualTo(10);
    }

    @Test
    void 并发支付只调用一次渠道且支付待确认期间不能取消() throws Exception {
        String orderId = orders.placeOrder(order("pay-once", new OrderItemCommand("P1", "S1", 1)));
        var command = new PayOrderCommand(orderId, "ALIPAY");
        gateway.block = true;

        var worker = Executors.newSingleThreadExecutor();
        try {
            var first = worker.submit(() -> payments.executePayment(command));
            assertThat(gateway.entered.await(10, SECONDS)).isTrue();

            var duplicate = payments.executePayment(command);
            assertThat(duplicate.status()).isEqualTo("CREATED");
            assertThatThrownBy(() -> orders.cancelOrder(orderId, "重复取消"))
                    .isInstanceOf(InvalidOrderStateException.class);

            gateway.allowResponse.countDown();
            var success = first.get(10, SECONDS);
            assertThat(success.status()).isEqualTo("SUCCESS");
            assertThat(success.paymentNo()).isEqualTo(duplicate.paymentNo());
            assertThat(payments.executePayment(command).paymentNo()).isEqualTo(success.paymentNo());
        } finally {
            gateway.allowResponse.countDown();
            worker.shutdownNow();
        }
        assertThat(gateway.payCalls.get()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM t_payment WHERE status = 'SUCCESS'")).isEqualTo(1);
        assertThat(stock("S1", "locked")).isZero();
    }

    @Test
    void 资格提交后进程退出_并发请求用原支付号补发一次() throws Exception {
        String orderId = orders.placeOrder(order("dispatch-retry", new OrderItemCommand("P1", "S1", 1)));
        insertUnsentPayment(orderId, "PAY-DISPATCH-RETRY");
        var command = new PayOrderCommand(orderId, "ALIPAY");

        var results = race(8, i -> payments.executePayment(command));
        assertThat(results).allMatch(result -> result.paymentNo().equals("PAY-DISPATCH-RETRY"));
        assertThat(gateway.payCalls.get()).isEqualTo(1);
        assertThat(payments.executePayment(command).status()).isEqualTo("SUCCESS");
        assertThat(stock("S1", "locked")).isZero();
    }

    @Test
    void 支付扫描恢复未发送的支付_且忽略租约仍有效的其他支付() {
        String orderId = orders.placeOrder(order("dispatch-job", new OrderItemCommand("P1", "S1", 1)));
        insertUnsentPayment(orderId, "PAY-DISPATCH-JOB");
        String activeOrderId = orders.placeOrder(order("dispatch-active", new OrderItemCommand("P1", "S1", 1)));
        insertUnsentPayment(activeOrderId, "PAY-DISPATCH-ACTIVE");
        jdbc.update("UPDATE t_payment SET dispatch_after = ? WHERE payment_no = ?",
                Timestamp.from(Instant.now().plusSeconds(300)), "PAY-DISPATCH-ACTIVE");

        payments.recoverDuePayments();
        payments.recoverDuePayments();

        assertThat(gateway.payCalls.get()).isEqualTo(1);
        assertThat(gateway.responses).containsOnlyKeys("PAY-DISPATCH-JOB");
        assertThat(jdbc.queryForObject("SELECT status FROM t_order WHERE order_id = ?", String.class, orderId))
                .isEqualTo("PAID");
        assertThat(jdbc.queryForObject("SELECT status FROM t_order WHERE order_id = ?", String.class, activeOrderId))
                .isEqualTo("PAYMENT_PENDING");
        assertThat(stock("S1", "locked")).isEqualTo(1);
    }

    private void insertUnsentPayment(String orderId, String paymentNo) {
        jdbc.update("UPDATE t_order SET status = 'PAYMENT_PENDING' WHERE order_id = ?", orderId);
        jdbc.update("""
                INSERT INTO t_payment (payment_no, order_id, amount, currency, channel, status, dispatch_after)
                SELECT ?, order_id, total_amount, currency, 'ALIPAY', 'CREATED', ?
                FROM t_order WHERE order_id = ?
                """, paymentNo, Timestamp.from(Instant.now().minusSeconds(1)), orderId);
    }

    @Test
    void 验签回调拒绝错币种与一分差额_查询可恢复且重复回调不重复扣库存() throws Exception {
        String orderId = orders.placeOrder(order("callback-buyer", new OrderItemCommand("P1", "S1", 1)));
        String paymentNo = "PAY-CALLBACK-TEST";
        insertUnsentPayment(orderId, paymentNo);
        var amount = jdbc.queryForObject("SELECT amount FROM t_payment WHERE payment_no = ?",
                BigDecimal.class, paymentNo);
        long minor = amount.movePointRight(2).longValueExact();
        String valid = callback(paymentNo, "CNY", minor);
        signedCallback(valid, false).andExpect(status().isUnauthorized());
        signedCallback(callback(paymentNo, "USD", minor), true).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("REVIEW_REQUIRED"));
        signedCallback(callback(paymentNo, "CNY", minor - 1), true).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("REVIEW_REQUIRED"));

        payments.recoverDuePayments();
        assertThat(gateway.payCalls.get()).isZero();
        assertThat(stock("S1", "locked")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM t_payment_review WHERE resolved_at IS NULL")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM t_payment WHERE status = 'SUCCESS'")).isZero();

        gateway.responses.put(paymentNo, PaymentGatewayResponse.success("CALLBACK-TXN", paymentNo,
                Money.fromMinorUnits(minor, "CNY"), PaymentChannel.ALIPAY));
        jdbc.update("UPDATE t_payment SET dispatch_after = ? WHERE payment_no = ?",
                Timestamp.from(Instant.now().minusSeconds(1)), paymentNo);
        payments.recoverDuePayments();
        signedCallback(valid, true).andExpect(status().isOk()).andExpect(jsonPath("$.data").value("ACCEPTED"));
        assertThat(count("SELECT count(*) FROM t_payment WHERE status = 'SUCCESS'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM t_payment_review WHERE resolved_at IS NOT NULL")).isEqualTo(1);
        assertThat(gateway.payCalls.get()).isZero();
        assertThat(stock("S1", "locked")).isZero();
        assertThat(stock("S1", "available")).isEqualTo(49);
    }

    private String callback(String paymentNo, String currency, long minor) {
        return """
                {"merchantId":"merchant-fixture","paymentNo":"%s","transactionNo":"CALLBACK-TXN",
                 "channel":"ALIPAY","currency":"%s","amountMinor":%d,"status":"CAPTURED"}
                """.formatted(paymentNo, currency, minor);
    }

    private ResultActions signedCallback(String body, boolean valid) throws Exception {
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(CALLBACK_FIXTURE.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        var signature = HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8)));
        return http.perform(post("/internal/payment-notifications").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("X-Payment-Timestamp", timestamp)
                .header("X-Payment-Signature", valid ? signature : "0".repeat(64)));
    }

    @Test
    void 渠道成功但响应超时_查询确认不再请求扣款() {
        String orderId = orders.placeOrder(order("payment-timeout", new OrderItemCommand("P1", "S1", 1)));
        gateway.loseResponse = true;
        var command = new PayOrderCommand(orderId, "ALIPAY");
        var pending = payments.executePayment(command);

        assertThat(pending.status()).isEqualTo("CREATED");
        assertThat(stock("S1", "locked")).isEqualTo(1);
        assertThat(payments.executePayment(command).status()).isEqualTo("SUCCESS");
        assertThat(payments.executePayment(command).status()).isEqualTo("SUCCESS");
        assertThat(gateway.payCalls.get()).isEqualTo(1);
        assertThat(stock("S1", "locked")).isZero();
    }

    @Test
    void 过期关单重复并发只释放一次_扫描后取得支付资格的订单保留() throws Exception {
        String expired = orders.placeOrder(order("expired", new OrderItemCommand("P1", "S1", 2)));
        String pending = orders.placeOrder(order("late-payment", new OrderItemCommand("P1", "S1", 3)));
        Instant cutoff = Instant.now().minusSeconds(300);
        jdbc.update("UPDATE t_order SET created_at = ?", Timestamp.from(cutoff.minusSeconds(5)));

        assertThat(orders.findExpiredCandidates(cutoff, 10))
                .containsExactlyInAnyOrder(OrderId.of(expired), OrderId.of(pending));
        insertUnsentPayment(pending, "PAY-BEFORE-CLOSE");
        var results = race(6, i -> orders.cancelIfExpired(OrderId.of(expired), cutoff));

        assertThat(results).filteredOn(Boolean::booleanValue).hasSize(1);
        assertThat(orders.cancelIfExpired(OrderId.of(pending), cutoff)).isFalse();
        assertThat(orders.findExpiredCandidates(cutoff, 10)).isEmpty();
        assertThat(stock("S1", "available")).isEqualTo(47);
        assertThat(stock("S1", "locked")).isEqualTo(3);
    }

    @Test
    void 渠道明确失败后可重试_取消只退成功的支付单() {
        String orderId = orders.placeOrder(order("refund", new OrderItemCommand("P1", "S1", 1)));
        var command = new PayOrderCommand(orderId, "ALIPAY");
        gateway.reject = true;
        var failed = payments.executePayment(command);
        assertThat(failed.status()).isEqualTo("FAILED");

        gateway.reject = false;
        var paid = payments.executePayment(command);
        assertThat(paid.status()).isEqualTo("SUCCESS");
        assertThat(paid.paymentNo()).isNotEqualTo(failed.paymentNo());
        String refundTrace = "4bf92f3577b34da6a3ce929d0e0e4737";
        try (var ignored = TradeTrace.open(refundTrace)) {
            orders.cancelOrder(orderId, "取消");
        }
        assertThat(count("SELECT count(*) FROM t_order WHERE status = 'CANCELLED'")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM t_payment WHERE status = 'REFUND_PENDING'")).isEqualTo(1);
        assertThat(gateway.refunds).isEmpty();
        assertThat(stock("S1", "available")).isEqualTo(50);
        assertThat(jdbc.queryForObject("SELECT refund_trace_id FROM t_payment WHERE payment_no = ?",
                String.class, paid.paymentNo())).isEqualTo(refundTrace);
        var confirmation = metrics.timer("commerce.refund.confirmation.duration");
        long confirmations = confirmation.count();

        gateway.loseRefundResponse = true;
        payments.recoverDueRefunds();
        assertThat(gateway.refunds).containsOnlyKeys(paid.paymentNo());
        assertThat(gateway.lastRefundTrace).isEqualTo(refundTrace);
        assertThat(TradeTrace.current()).isNull();
        assertThat(confirmation.count()).isEqualTo(confirmations);
        assertThat(count("SELECT count(*) FROM t_payment WHERE status = 'REFUND_PENDING'")).isEqualTo(1);

        gateway.loseRefundResponse = false;
        jdbc.update("UPDATE t_payment SET dispatch_after = NULL WHERE payment_no = ?", paid.paymentNo());
        payments.recoverDueRefunds();
        assertThat(gateway.refundCalls.get()).isEqualTo(2);
        assertThat(gateway.refunds).containsOnlyKeys(paid.paymentNo());
        assertThat(gateway.lastRefundTrace).isEqualTo(refundTrace);
        assertThat(confirmation.count()).isEqualTo(confirmations + 1);
        assertThat(count("SELECT count(*) FROM t_payment WHERE status = 'REFUNDED'")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT third_party_txn_no FROM t_payment WHERE payment_no = ?",
                String.class, paid.paymentNo())).isEqualTo(paid.thirdPartyTxnNo());
    }

    @Test
    void 支付拒绝只计入请求指标_不改变已提交支付结果计数() {
        var requests = metrics.counter("commerce.payment.requests", "outcome", "rejected");
        var succeeded = metrics.counter("commerce.payment", "outcome", "succeeded");
        double rejectedBefore = requests.count();
        double succeededBefore = succeeded.count();

        assertThatThrownBy(() -> payments.executePayment(new PayOrderCommand("ORD-NOT-FOUND", "ALIPAY")))
                .isInstanceOf(DomainException.class);

        assertThat(requests.count()).isEqualTo(rejectedBefore + 1);
        assertThat(succeeded.count()).isEqualTo(succeededBefore);
    }

    @Test
    void HTTP幂等键冲突与TraceId回传_成功指标只计算一次() throws Exception {
        String traceParent = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";
        var created = metrics.counter("commerce.checkout", "outcome", "created");
        var replayed = metrics.counter("commerce.checkout", "outcome", "replayed");
        double createdBefore = created.count();
        double replayedBefore = replayed.count();
        var original = order("http", new OrderItemCommand("P1", "S1", 1));
        String originalBody = json.writeValueAsString(original);

        String first = http.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON).content(originalBody)
                        .header("Idempotency-Key", "http-1").header("traceparent", traceParent))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Trace-Id", "4bf92f3577b34da6a3ce929d0e0e4736"))
                .andReturn().getResponse().getContentAsString();
        String replay = http.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON).content(originalBody)
                        .header("Idempotency-Key", "http-1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(replay).get("data")).isEqualTo(json.readTree(first).get("data"));

        var changed = order("http", new OrderItemCommand("P1", "S1", 2));
        http.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(changed))
                        .header("Idempotency-Key", "http-1"))
                .andExpect(status().isConflict());
        assertThat(created.count() - createdBefore).isEqualTo(1);
        assertThat(replayed.count() - replayedBefore).isEqualTo(1);
    }

    @Test
    void REQUIRED内部失败后外层捕获_提交时仍然回滚() {
        var required = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> required.executeWithoutResult(outer -> {
            jdbc.update("INSERT INTO t_checkout_buyer (customer_id) VALUES ('outer')");
            assertThatThrownBy(() -> required.executeWithoutResult(inner -> {
                jdbc.update("INSERT INTO t_checkout_buyer (customer_id) VALUES ('required')");
                throw new DomainException("内层失败");
            })).isInstanceOf(DomainException.class);
        })).isInstanceOf(UnexpectedRollbackException.class);
        assertThat(count("SELECT count(*) FROM t_checkout_buyer")).isZero();
    }

    @Test
    void REQUIRES_NEW提交独立记录_外层回滚时记录保留() {
        var outerTransaction = new TransactionTemplate(transactionManager);
        var requiresNew = new TransactionTemplate(transactionManager);
        requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> outerTransaction.executeWithoutResult(outer -> {
            jdbc.update("INSERT INTO t_checkout_buyer (customer_id) VALUES ('checkout')");
            requiresNew.executeWithoutResult(inner ->
                    jdbc.update("INSERT INTO t_checkout_buyer (customer_id) VALUES ('audit')"));
            throw new DomainException("外层失败");
        })).isInstanceOf(DomainException.class);

        assertThat(jdbc.queryForList("SELECT customer_id FROM t_checkout_buyer", String.class))
                .containsExactly("audit");
    }

    @Test
    void JDBC的NESTED使用保存点_回滚内层但保留外层写入() {
        var jdbcTransactions = new DataSourceTransactionManager(dataSource);
        var outerTransaction = new TransactionTemplate(jdbcTransactions);
        var nested = new TransactionTemplate(jdbcTransactions);
        nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);

        outerTransaction.executeWithoutResult(outer -> {
            jdbc.update("INSERT INTO t_checkout_buyer (customer_id) VALUES ('checkout')");
            assertThatThrownBy(() -> nested.executeWithoutResult(inner -> {
                jdbc.update("INSERT INTO t_checkout_buyer (customer_id) VALUES ('nested')");
                throw new DomainException("内层失败");
            })).isInstanceOf(DomainException.class);
        });

        assertThat(jdbc.queryForList("SELECT customer_id FROM t_checkout_buyer", String.class))
                .containsExactly("checkout");
    }

    private PlaceOrderCommand order(String buyer, OrderItemCommand... items) {
        return new PlaceOrderCommand(buyer, "广东省", "深圳市", "南山区", "科技园路1号", List.of(items));
    }

    private int count(String query) {
        return jdbc.queryForObject(query, Integer.class);
    }

    private int stock(String skuId, String column) {
        return jdbc.queryForObject("SELECT " + column + " FROM t_inventory WHERE sku_id = ?", Integer.class, skuId);
    }

    private <T> List<T> race(int count, IntFunction<T> action) throws Exception {
        var workers = Executors.newFixedThreadPool(count);
        var barrier = new CyclicBarrier(count);
        try {
            List<Future<T>> attempts = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                attempts.add(workers.submit(() -> {
                    barrier.await(10, SECONDS);
                    return action.apply(index);
                }));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> attempt : attempts) {
                results.add(attempt.get(15, SECONDS));
            }
            return results;
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "ddd.test.jdbc-url", matches = "jdbc:postgresql:.*")
    void 旧PostgreSQL账套显式登记后保留订单并扩展状态() {
        String schema = "migration_" + UUID.randomUUID().toString().replace("-", "");
        try {
            Flyway.configure().dataSource(dataSource).schemas(schema).target("1").load().migrate();
            jdbc.execute("DROP TABLE " + schema + ".flyway_schema_history");
            String orders = schema + ".t_order";
            jdbc.update("INSERT INTO " + orders + " (order_id, status) VALUES (?, ?)", "ORD-LEGACY", "CREATED");
            var cancelledAt = Instant.parse("2025-01-01T00:00:00Z");
            jdbc.update("INSERT INTO " + orders + " (order_id, status, cancelled_at) VALUES (?, ?, ?)",
                    "ORD-REFUNDED", "CANCELLED", Timestamp.from(cancelledAt));
            jdbc.update("INSERT INTO " + schema + ".t_payment (payment_no, order_id, status, amount) VALUES (?, ?, ?, ?)",
                    "PAY-REFUNDED", "ORD-REFUNDED", "REFUNDED", new BigDecimal("12.34"));
            assertThatThrownBy(() -> jdbc.update("UPDATE " + orders + " SET status = 'PAYMENT_PENDING'"))
                    .hasMessageContaining("t_order_status_check");

            assertThatThrownBy(() -> Flyway.configure().dataSource(dataSource).schemas(schema).load().migrate())
                    .isInstanceOf(FlywayException.class).hasMessageContaining("non-empty schema");
            Flyway.configure().dataSource(dataSource).schemas(schema).baselineVersion("1")
                    .baselineOnMigrate(true).load().migrate();

            assertThat(jdbc.queryForObject("SELECT status FROM " + orders + " WHERE order_id = ?",
                    String.class, "ORD-LEGACY")).isEqualTo("CREATED");
            assertThat(jdbc.update("UPDATE " + orders + " SET status = 'PAYMENT_PENDING' WHERE order_id = ?",
                    "ORD-LEGACY")).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT refund_requested_at FROM " + schema
                    + ".t_payment WHERE payment_no = 'PAY-REFUNDED'", Timestamp.class).toInstant())
                    .isEqualTo(cancelledAt);
            assertThat(jdbc.queryForObject("SELECT currency FROM " + orders + " WHERE order_id = ?",
                    String.class, "ORD-LEGACY")).isEqualTo("CNY");
            assertThat(jdbc.queryForObject("SELECT amount FROM " + schema + ".t_payment WHERE payment_no = ?",
                    BigDecimal.class, "PAY-REFUNDED")).isEqualByComparingTo("12.34");
            assertThat(jdbc.queryForObject("SELECT currency FROM " + schema + ".t_payment WHERE payment_no = ?",
                    String.class, "PAY-REFUNDED")).isEqualTo("CNY");
        } finally {
            jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    @Test
    void 测试库门禁拦截开发库和数据库名称覆盖() {
        assertThat(DatabaseGuard.isDedicated(
                "jdbc:h2:mem:checkout-race;DB_CLOSE_DELAY=-1")).isTrue();
        assertThat(DatabaseGuard.isDedicated(
                "jdbc:postgresql://127.0.0.1:5433/ddd_ecommerce_test_1")).isTrue();
        assertThat(DatabaseGuard.isDedicated(
                "jdbc:postgresql://127.0.0.1:5432/ddd_ecommerce_dev")).isFalse();
        assertThat(DatabaseGuard.isDedicated(
                "jdbc:postgresql://127.0.0.1:5432/ddd_ecommerce_test?PGDBNAME=ddd_ecommerce_dev")).isFalse();
    }

    static class DatabaseGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            var environment = context.getEnvironment();
            var url = environment.getProperty("spring.datasource.url", "");
            var poolUrl = environment.getProperty("spring.datasource.hikari.jdbc-url", url);
            if (!isDedicated(url) || !isDedicated(poolUrl)) {
                throw new IllegalStateException(
                        "Checkout tests require the fixed H2 memory database or a disposable ddd_ecommerce_test database");
            }
        }

        static boolean isDedicated(String url) {
            if (url.equals("jdbc:h2:mem:checkout-race;DB_CLOSE_DELAY=-1")) {
                return true;
            }
            var properties = Driver.parseURL(url, new Properties());
            if (properties == null) {
                return false;
            }
            String database = PGProperty.PG_DBNAME.get(properties);
            return database != null && database.matches("ddd_ecommerce_test(?:_[a-z0-9_]+)?");
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class GatewayConfiguration {
        @Bean
        @Primary
        TestGateway testGateway() {
            return new TestGateway();
        }
    }

    static class TestGateway implements PaymentGateway {
        final AtomicInteger payCalls = new AtomicInteger();
        final AtomicInteger refundCalls = new AtomicInteger();
        final ConcurrentHashMap<String, String> refunds = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, PaymentGatewayResponse> responses = new ConcurrentHashMap<>();
        volatile CountDownLatch entered;
        volatile CountDownLatch allowResponse;
        volatile boolean block;
        volatile boolean loseResponse;
        volatile boolean reject;
        volatile boolean loseRefundResponse;
        volatile String lastRefundTrace;

        void reset() {
            payCalls.set(0);
            responses.clear();
            entered = new CountDownLatch(1);
            allowResponse = new CountDownLatch(1);
            block = false;
            loseResponse = false;
            reject = false;
            loseRefundResponse = false;
            lastRefundTrace = null;
            refundCalls.set(0);
            refunds.clear();
        }

        @Override
        public PaymentGatewayResponse pay(PaymentGatewayRequest request) {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            payCalls.incrementAndGet();
            if (block) {
                entered.countDown();
                try {
                    assertThat(allowResponse.await(10, SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }
            var response = reject ? PaymentGatewayResponse.failure("渠道拒绝")
                    : PaymentGatewayResponse.success("TXN-" + request.paymentNo(), request.paymentNo(), request.amount(), request.channel());
            responses.put(request.paymentNo(), response);
            if (loseResponse) {
                throw new PaymentResultUnknownException("渠道响应超时");
            }
            return response;
        }

        @Override
        public Optional<PaymentGatewayResponse> query(PaymentGatewayRequest request) {
            return Optional.ofNullable(responses.get(request.paymentNo()));
        }

        @Override
        public PaymentGatewayResponse refund(PaymentGatewayRequest request) {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            lastRefundTrace = TradeTrace.current();
            refundCalls.incrementAndGet();
            String transaction = refunds.computeIfAbsent(request.paymentNo(), paymentNo -> "REFUND-" + paymentNo);
            if (loseRefundResponse) {
                throw new PaymentResultUnknownException("退款渠道响应超时");
            }
            return PaymentGatewayResponse.success(transaction, request.paymentNo(), request.amount(), request.channel());
        }
    }
}
