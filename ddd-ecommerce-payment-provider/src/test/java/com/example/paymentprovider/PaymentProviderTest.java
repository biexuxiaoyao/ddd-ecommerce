package com.example.paymentprovider;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

    @Autowired
    private ObjectMapper json;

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
        assertThat(jdbc.sql("SELECT refund_transaction_no FROM channel_payment WHERE payment_no = :payment")
                .param("payment", "PAY-HTTP-1").query(String.class).single()).isEqualTo("SIM-REFUND-SIM-TXN-PAY-HTTP-1");
    }

    @Test
    void 并发重发同一支付号只会写入一笔扣款() throws Exception {
        int concurrency = 6;
        var barrier = new CyclicBarrier(concurrency);
        var workers = Executors.newFixedThreadPool(concurrency);
        try {
            var responses = IntStream.range(0, concurrency).mapToObj(i -> workers.submit(() -> {
                barrier.await(5, SECONDS);
                return ledger.charge("PAY-CONCURRENT", new BigDecimal("5.00"), "WECHAT_PAY", "CNY");
            })).toList();
            for (var response : responses) {
                assertThat(response.get(5, SECONDS)).isEqualTo("SIM-TXN-PAY-CONCURRENT");
            }
            assertThat(jdbc.sql("SELECT count(*) FROM channel_payment WHERE payment_no = :payment")
                    .param("payment", "PAY-CONCURRENT").query(Long.class).single()).isEqualTo(1L);
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void 渠道用原币种核算部分退款_防止超退与整单退款重叠() throws Exception {
        String payment = PAYMENTS + "PAY-JPY";
        String charge = """
                {"amount":100,"channel":"ALIPAY","currency":"JPY"}
                """;
        String partial = """
                {"amount":60,"channel":"ALIPAY","currency":"JPY"}
                """;
        http.perform(post(payment).contentType(MediaType.APPLICATION_JSON).content(charge))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currency").value("JPY"));
        http.perform(post(payment).contentType(MediaType.APPLICATION_JSON).content(charge.replace("100", "100.01")))
                .andExpect(status().isBadRequest());
        String refunds = payment + "/partial-refunds/";
        for (int i = 0; i < 2; i++) {
            http.perform(post(refunds + "R-1").contentType(MediaType.APPLICATION_JSON).content(partial))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.refundNo").value("R-1"))
                    .andExpect(jsonPath("$.transactionNo").value("SIM-PART-R-1"));
        }
        http.perform(get(refunds + "R-1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("JPY")).andExpect(jsonPath("$.amount").value(60));
        http.perform(post(refunds + "R-1").contentType(MediaType.APPLICATION_JSON).content(partial.replace("60", "59")))
                .andExpect(status().isConflict());
        http.perform(post(refunds + "R-2").contentType(MediaType.APPLICATION_JSON).content(partial))
                .andExpect(status().isConflict());
        http.perform(post(payment + "/refund").contentType(MediaType.APPLICATION_JSON).content(charge))
                .andExpect(status().isConflict());
        assertThat(jdbc.sql("SELECT count(*) FROM channel_partial_refund WHERE payment_no = :payment")
                .param("payment", "PAY-JPY").query(Long.class).single()).isEqualTo(1L);
    }

    @Test
    void 日账单鉴权后按UTC日导出并签名原始流水(@TempDir Path workspace) throws Exception {
        var date = LocalDate.of(2025, 2, 4);
        ledger.charge("PAY-STATEMENT", new BigDecimal("1.234"), "UNION_PAY", "KWD");
        ledger.refundPart("PAY-STATEMENT", "REF-STATEMENT", new BigDecimal("0.234"), "UNION_PAY", "KWD");
        jdbc.sql("""
                UPDATE channel_payment SET captured_at = TIMESTAMP WITH TIME ZONE '2025-02-04 23:59:59+00'
                WHERE payment_no = 'PAY-STATEMENT'
                """).update();
        jdbc.sql("""
                UPDATE channel_partial_refund SET refunded_at = TIMESTAMP WITH TIME ZONE '2025-02-04 23:59:59+00'
                WHERE refund_no = 'REF-STATEMENT'
                """).update();

        String endpoint = PAYMENTS + "statements/UNION_PAY/";
        http.perform(get(endpoint + date)).andExpect(status().isNotFound());

        var keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var privateKey = workspace.resolve("provider-private.pem");
        Files.writeString(privateKey, "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getEncoder().encodeToString(keys.getPrivate().getEncoded()) + "\n-----END PRIVATE KEY-----\n");
        String token = "fixture-token-for-provider-statement-export";
        var statements = MockMvcBuilders.standaloneSetup(
                new PaymentStatementController(ledger, json, "merchant-fixture", "key-fixture", token, privateKey.toString()))
                .build();
        statements.perform(get(endpoint + date)).andExpect(status().isUnauthorized());
        statements.perform(get(endpoint + date).header("Authorization", "Bearer " + token + "-incorrect"))
                .andExpect(status().isUnauthorized());
        var result = statements.perform(get(endpoint + date).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Statement-Merchant", "merchant-fixture"))
                .andExpect(header().string("X-Statement-Key-Id", "key-fixture"))
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andExpect(jsonPath("$.entries[0].kind").value("CAPTURE"))
                .andExpect(jsonPath("$.entries[0].currency").value("KWD"))
                .andExpect(jsonPath("$.entries[0].amount").value(1.234))
                .andExpect(jsonPath("$.entries[1].kind").value("PARTIAL_REFUND"))
                .andExpect(jsonPath("$.entries[1].transactionNo").value("SIM-PART-REF-STATEMENT")).andReturn();
        var verifier = Signature.getInstance("Ed25519");
        verifier.initVerify(keys.getPublic());
        verifier.update(("ddd-ecommerce-payment-statement-v1\nmerchant-fixture\nkey-fixture\nUNION_PAY\n"
                + date + "\n").getBytes(StandardCharsets.US_ASCII));
        verifier.update(result.getResponse().getContentAsByteArray());
        assertThat(verifier.verify(Base64.getUrlDecoder().decode(
                result.getResponse().getHeader("X-Statement-Signature")))).isTrue();
        statements.perform(get(endpoint + date.plusDays(1)).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries.length()").value(0));
        statements.perform(get(endpoint + LocalDate.now(ZoneOffset.UTC)).header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }
}
