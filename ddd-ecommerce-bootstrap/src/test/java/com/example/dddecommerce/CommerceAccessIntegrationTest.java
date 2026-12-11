package com.example.dddecommerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.dddecommerce.application.payment.PaymentApplicationService;
import com.example.dddecommerce.application.payment.PartialRefundService;
import com.example.dddecommerce.domain.inventory.Inventory;
import com.example.dddecommerce.domain.inventory.InventoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:commerce-access;DB_CLOSE_DELAY=-1",
        "spring.datasource.hikari.jdbc-url=jdbc:h2:mem:commerce-access;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "app.ai.provider=mock",
        "app.demo.seed=true",
        "app.payment.recovery.enabled=false",
        "ECOMMERCE_BUYER_A_TOKEN=fixture-buyer-a",
        "ECOMMERCE_BUYER_B_TOKEN=fixture-buyer-b",
        "ECOMMERCE_SELLER_A_TOKEN=fixture-seller-a",
        "ECOMMERCE_SELLER_B_TOKEN=fixture-seller-b"
})
@ActiveProfiles("access-control")
@AutoConfigureMockMvc
class CommerceAccessIntegrationTest {

    @Autowired
    private MockMvc http;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PaymentApplicationService payments;
    @Autowired
    private PartialRefundService refunds;
    @Autowired
    private InventoryRepository inventory;

    @Test
    void 接口门禁区分公开商品_未登录和角色错误() throws Exception {
        http.perform(get("/api/products/P1")).andExpect(status().isOk());
        http.perform(get("/api/orders/customers/buyer-a")).andExpect(status().isUnauthorized());
        http.perform(as(get("/api/orders/customers/buyer-a"), "unknown")).andExpect(status().isUnauthorized());
        http.perform(as(get("/api/orders/customers/buyer-a"), "seller-a")).andExpect(status().isForbidden());
        http.perform(as(patch("/api/products/P1/skus/S1/price"), "buyer-a")).andExpect(status().isForbidden());
    }

    @Test
    void 认证买家只能创建和操作自己的订单_商家只能发自己的货() throws Exception {
        http.perform(as(post("/api/orders"), "buyer-b").content(orderBody("buyer-a", """
                {"productId":"P1","skuId":"S1","quantity":1}
                """))).andExpect(status().isForbidden());
        String orderId = data(http.perform(as(post("/api/orders"), "buyer-a").content(orderBody("buyer-a", """
                {"productId":"P1","skuId":"S1","quantity":1}
                """))).andExpect(status().isOk()).andReturn());

        http.perform(as(get("/api/orders/{id}", orderId), "buyer-a")).andExpect(status().isOk());
        http.perform(as(get("/api/orders/{id}", orderId), "buyer-b")).andExpect(status().isForbidden());
        http.perform(as(get("/api/orders/customers/buyer-a"), "buyer-b")).andExpect(status().isForbidden());
        http.perform(as(get("/api/carts/buyer-a"), "buyer-b")).andExpect(status().isForbidden());
        http.perform(as(post("/api/orders/{id}/cancel", orderId), "buyer-b").content("""
                {"reason":"权限测试"}
                """)).andExpect(status().isForbidden());

        String payment = """
                {"orderId":"%s","channel":"ALIPAY"}
                """.formatted(orderId);
        http.perform(as(post("/api/payments"), "buyer-b").content(payment)).andExpect(status().isForbidden());
        http.perform(as(post("/api/payments"), "buyer-a").content(payment))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("SUCCESS"));
        http.perform(as(post("/api/orders/{id}/ship", orderId), "buyer-a")).andExpect(status().isForbidden());
        http.perform(as(post("/api/orders/{id}/ship", orderId), "seller-b")).andExpect(status().isForbidden());
        http.perform(as(post("/api/orders/{id}/ship", orderId), "seller-a")).andExpect(status().isOk());
        http.perform(as(post("/api/orders/{id}/confirm", orderId), "buyer-b")).andExpect(status().isForbidden());
        http.perform(as(post("/api/orders/{id}/confirm", orderId), "buyer-a")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT seller_id FROM t_order WHERE order_id = ?", String.class, orderId))
                .isEqualTo("seller-a");
    }

    @Test
    void 商品商家来自凭据_新商品发号独立于演示数据且改价沿用原SKU记录() throws Exception {
        String product = data(http.perform(as(post("/api/products"), "seller-b").content("""
                {"name":"卖家乙的商品","description":"集成测试","skus":[{"spec":"标准","price":"12.34"}]}
                """)).andExpect(status().isOk()).andReturn());
        String sku = jdbc.queryForObject("SELECT sku_id FROM t_sku WHERE product_id = ?", String.class, product);
        Long row = jdbc.queryForObject("SELECT id FROM t_sku WHERE sku_id = ?", Long.class, sku);
        assertThat(product).startsWith("P-").hasSize(24);
        assertThat(sku).startsWith("S-").hasSize(24);
        assertThat(jdbc.queryForObject("SELECT seller_id FROM t_product WHERE product_id = ?", String.class, product))
                .isEqualTo("seller-b");

        String price = "{\"price\":\"20.00\"}";
        http.perform(as(patch("/api/products/{id}/skus/{sku}/price", product, sku), "seller-a").content(price))
                .andExpect(status().isForbidden());
        http.perform(as(patch("/api/products/{id}/skus/{sku}/price", product, sku), "seller-b").content(price))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT id FROM t_sku WHERE sku_id = ?", Long.class, sku)).isEqualTo(row);
        http.perform(get("/api/products/{id}", product)).andExpect(jsonPath("$.data.skus[0].price").value("¥20.00"));
        http.perform(as(get("/api/inventory/S1"), "seller-b")).andExpect(status().isForbidden());
        http.perform(as(get("/api/inventory/S1"), "seller-a")).andExpect(status().isOk());
    }

    @Test
    void 权限模式拒绝同一订单混入不同商家的商品() throws Exception {
        http.perform(as(post("/api/orders"), "buyer-a").content(orderBody("buyer-a", """
                {"productId":"P1","skuId":"S1","quantity":1},
                {"productId":"P3","skuId":"S4","quantity":1}
                """))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("订单商品必须归属同一商家，请分开下单"));
    }

    @Test
    void 退款查询只返回本人订单并反映后台确认() throws Exception {
        String orderId = data(http.perform(as(post("/api/orders"), "buyer-a").content(orderBody("buyer-a", """
                {"productId":"P1","skuId":"S1","quantity":1}
                """))).andExpect(status().isOk()).andReturn());
        String refund = "/api/orders/" + orderId + "/refund";
        http.perform(as(get(refund), "buyer-a")).andExpect(jsonPath("$.data.status").value("NOT_REQUESTED"));
        http.perform(as(post("/api/payments"), "buyer-a").content("""
                {"orderId":"%s","channel":"ALIPAY"}
                """.formatted(orderId))).andExpect(status().isOk());
        http.perform(as(post("/api/orders/{id}/cancel", orderId), "buyer-a").content("""
                {"reason":"退款进度测试"}
                """)).andExpect(status().isOk());
        http.perform(as(get(refund), "buyer-b")).andExpect(status().isForbidden());
        http.perform(as(get(refund), "seller-a")).andExpect(status().isForbidden());
        http.perform(as(get(refund), "buyer-a")).andExpect(jsonPath("$.data.status").value("REFUND_PENDING"))
                .andExpect(jsonPath("$.data.requestedAt").isNotEmpty());
        payments.recoverDueRefunds();
        http.perform(as(get(refund), "buyer-a")).andExpect(jsonPath("$.data.status").value("REFUNDED"))
                .andExpect(jsonPath("$.data.confirmedAt").isNotEmpty());
    }

    @Test
    void 日元订单贯穿支付_并发退款只预占一笔且同键复用流水() throws Exception {
        String product = data(http.perform(as(post("/api/products"), "seller-a").content("""
                {"name":"日元实验商品","skus":[{"spec":"标准","price":"100","currency":"JPY"}]}
                """)).andExpect(status().isOk()).andReturn());
        String sku = jdbc.queryForObject("SELECT sku_id FROM t_sku WHERE product_id = ?", String.class, product);
        inventory.save(Inventory.create(sku, 2));
        String orderId = data(http.perform(as(post("/api/orders"), "buyer-a").content(orderBody("buyer-a", """
                {"productId":"%s","skuId":"%s","quantity":1}
                """.formatted(product, sku)))).andExpect(status().isOk()).andReturn());
        http.perform(as(get("/api/orders/{id}", orderId), "buyer-a"))
                .andExpect(jsonPath("$.data.currency").value("JPY"))
                .andExpect(jsonPath("$.data.totalAmountMinor").value(100));
        http.perform(as(post("/api/payments"), "buyer-a").content("""
                {"orderId":"%s","channel":"ALIPAY"}
                """.formatted(orderId))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.currency").value("JPY"))
                .andExpect(jsonPath("$.data.amountMinor").value(100));

        String path = "/api/orders/" + orderId + "/partial-refunds";
        http.perform(partialRefund(path, "early", 60, "JPY")).andExpect(status().isBadRequest());
        http.perform(as(post("/api/orders/{id}/ship", orderId), "seller-a")).andExpect(status().isOk());
        http.perform(partialRefund(path, "wrong-currency", 60, "CNY")).andExpect(status().isBadRequest());
        http.perform(as(post(path), "buyer-a")).andExpect(status().isForbidden());
        http.perform(as(get(path), "buyer-b")).andExpect(status().isForbidden());

        var gate = new CyclicBarrier(2);
        List<MvcResult> responses;
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> {
                gate.await(5, SECONDS);
                return http.perform(partialRefund(path, "first", 60, "JPY")).andReturn();
            });
            var second = executor.submit(() -> {
                gate.await(5, SECONDS);
                return http.perform(partialRefund(path, "second", 60, "JPY")).andReturn();
            });
            responses = List.of(first.get(10, SECONDS), second.get(10, SECONDS));
        } finally {
            executor.shutdownNow();
        }
        assertThat(responses).extracting(result -> result.getResponse().getStatus()).containsExactlyInAnyOrder(200, 400);
        int winner = responses.get(0).getResponse().getStatus() == 200 ? 0 : 1;
        String key = winner == 0 ? "first" : "second";
        String refundNo = json.readTree(responses.get(winner).getResponse().getContentAsByteArray())
                .path("data").path("refundNo").asText();
        http.perform(partialRefund(path, key, 60, "JPY")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refundNo").value(refundNo));
        http.perform(partialRefund(path, key, 59, "JPY")).andExpect(status().isBadRequest());

        refunds.recover();
        refunds.recover();
        http.perform(as(get(path), "buyer-a")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].refundNo").value(refundNo))
                .andExpect(jsonPath("$.data[0].status").value("SUCCEEDED"));
        http.perform(partialRefund(path, "balance-plus-one", 41, "JPY")).andExpect(status().isBadRequest());
        http.perform(partialRefund(path, "balance", 40, "JPY")).andExpect(status().isOk());
    }

    private static MockHttpServletRequestBuilder partialRefund(String path, String key, long minor, String currency) {
        return as(post(path), "seller-a").header("Idempotency-Key", key)
                .content("""
                        {"amountMinor":%d,"currency":"%s"}
                        """.formatted(minor, currency));
    }

    private String data(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray()).get("data").asText();
    }

    private static String orderBody(String buyer, String items) {
        return """
                {"customerId":"%s","province":"广东省","city":"深圳市","district":"南山区","detail":"实验地址",
                 "items":[%s]}
                """.formatted(buyer, items);
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, String actor) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer fixture-" + actor)
                .contentType(MediaType.APPLICATION_JSON);
    }
}
