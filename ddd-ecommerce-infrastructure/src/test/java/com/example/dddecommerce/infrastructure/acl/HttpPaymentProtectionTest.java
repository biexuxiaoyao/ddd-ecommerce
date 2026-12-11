package com.example.dddecommerce.infrastructure.acl;

import com.example.dddecommerce.domain.payment.gateway.PaymentResultUnknownException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class HttpPaymentProtectionTest {

    @Test
    void 熔断开放期间不访问渠道_半开探测成功后恢复() {
        var metrics = new SimpleMeterRegistry();
        try {
            var protection = new HttpPaymentProtection(metrics, 2, 2, 2, 800);
            var calls = new AtomicInteger();
            for (int i = 0; i < 2; i++) {
                assertThatThrownBy(() -> protection.call(() -> {
                    calls.incrementAndGet();
                    throw new PaymentResultUnknownException("渠道超时");
                })).hasMessage("渠道超时");
            }
            assertThatThrownBy(() -> protection.call(calls::incrementAndGet))
                    .isInstanceOf(PaymentResultUnknownException.class);
            assertThat(calls.get()).isEqualTo(2);

            await().atMost(Duration.ofSeconds(4)).ignoreException(PaymentResultUnknownException.class)
                    .untilAsserted(() -> assertThat(protection.call(calls::incrementAndGet)).isEqualTo(3));
            assertThat(protection.call(calls::incrementAndGet)).isEqualTo(4);
            assertThat(metrics.counter("commerce.payment.channel.transitions", "state", "HALF_OPEN").count())
                    .isEqualTo(1);
            assertThat(metrics.counter("commerce.payment.channel.transitions", "state", "CLOSED").count())
                    .isEqualTo(1);
        } finally {
            metrics.close();
        }
    }

    @Test
    void 并发隔离拒绝多余调用且释放许可后可继续执行() throws Exception {
        var pool = Executors.newSingleThreadExecutor();
        var metrics = new SimpleMeterRegistry();
        try {
            var protection = new HttpPaymentProtection(metrics, 1, 2, 2, 1000);
            var entered = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var first = pool.submit(() -> protection.call(() -> {
                entered.countDown();
                try {
                    assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
                    return "first";
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }));
            try {
                assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> protection.call(() -> {
                    throw new AssertionError("隔离已满时不应调用渠道");
                })).isInstanceOf(PaymentResultUnknownException.class);
                assertThat(metrics.counter("commerce.payment.channel.rejected", "reason", "busy").count())
                        .isEqualTo(1);
            } finally {
                release.countDown();
            }
            assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo("first");
            assertThat(protection.call(() -> "next")).isEqualTo("next");
        } finally {
            pool.shutdownNow();
            metrics.close();
        }
    }
}
