package com.example.paymentprovider;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:payment-provider-test")
@AutoConfigureMockMvc
class PaymentProviderTest {

    private static final String PAYMENTS = "/internal/payments/";
    private static final String CHARGE = """
            {"amount":12.50,"channel":"ALIPAY"}
            """;

    @Autowired
    private MockMvc http;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private ChannelLedger ledger;

    @Test
    void 重复扣款与退款复用渠道流水_金额不一致返回冲突() throws Exception {
        String payment = PAYMENTS + "PAY-HTTP-1";
        http.perform(get(payment)).andExpect(status().isNotFound());
        for (int i = 0; i < 2; i++) {
            http.perform(post(payment).contentType(MediaType.APPLICATION_JSON).content(CHARGE))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.transactionNo").value("SIM-TXN-PAY-HTTP-1"));
        }
        http.perform(get(payment)).andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionNo").value("SIM-TXN-PAY-HTTP-1"));
        http.perform(post(payment).contentType(MediaType.APPLICATION_JSON).content("""
                        {"amount":99.00,"channel":"ALIPAY"}
                        """))
                .andExpect(status().isConflict());
        for (int i = 0; i < 2; i++) {
            http.perform(post(payment + "/refund").contentType(MediaType.APPLICATION_JSON).content(CHARGE))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.transactionNo").value("SIM-REFUND-SIM-TXN-PAY-HTTP-1"));
        }
        assertThat(jdbc.sql("SELECT refund_transaction_no FROM channel_payment WHERE payment_no = ?")
                .param("PAY-HTTP-1").query(String.class).single()).isEqualTo("SIM-REFUND-SIM-TXN-PAY-HTTP-1");
    }

    @Test
    void 并发重发同一支付号只会写入一笔扣款() throws Exception {
        int concurrency = 6;
        var barrier = new CyclicBarrier(concurrency);
        var workers = Executors.newFixedThreadPool(concurrency);
        try {
            var responses = IntStream.range(0, concurrency).mapToObj(i -> workers.submit(() -> {
                barrier.await(5, SECONDS);
                return ledger.charge("PAY-CONCURRENT", new BigDecimal("5.00"), "WECHAT_PAY");
            })).toList();
            for (var response : responses) {
                assertThat(response.get(5, SECONDS)).isEqualTo("SIM-TXN-PAY-CONCURRENT");
            }
            assertThat(jdbc.sql("SELECT count(*) FROM channel_payment WHERE payment_no = ?")
                    .param("PAY-CONCURRENT").query(Long.class).single()).isEqualTo(1L);
        } finally {
            workers.shutdownNow();
        }
    }
}
