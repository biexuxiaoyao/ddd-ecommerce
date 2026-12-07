package com.example.dddecommerce.infrastructure.acl;

import com.example.dddecommerce.domain.payment.gateway.PaymentGateway;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayRequest;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import com.example.dddecommerce.domain.payment.gateway.PaymentResultUnknownException;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;

@Component
@ConditionalOnProperty(name = "app.payment.gateway", havingValue = "http")
public class HttpPaymentGateway implements PaymentGateway {

    private static final String PAYMENT = "/internal/payments/{paymentNo}";

    private final RestClient client;

    public HttpPaymentGateway(
            RestClient.Builder builder,
            @Value("${app.payment.http.base-url:http://127.0.0.1:8091}") String baseUrl,
            @Value("${app.payment.http.connect-timeout-ms:1000}") int connectTimeoutMs,
            @Value("${app.payment.http.read-timeout-ms:5000}") int readTimeoutMs) {
        if (readTimeoutMs <= 0) {
            throw new IllegalArgumentException("支付渠道读取超时必须为正数");
        }
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs)).build());
        factory.setReadTimeout(readTimeoutMs);
        client = builder.baseUrl(baseUrl).requestFactory(factory).requestInterceptor((request, body, execution) -> {
            String traceId = MDC.get("traceId");
            if (traceId != null) {
                request.getHeaders().set("X-Trace-Id", traceId);
            }
            return execution.execute(request, body);
        }).build();
    }

    @Override
    public PaymentGatewayResponse pay(PaymentGatewayRequest request) {
        return post(PAYMENT, request, "扣款");
    }

    @Override
    public Optional<PaymentGatewayResponse> query(PaymentGatewayRequest request) {
        try {
            return Optional.of(toResponse(client.get().uri(PAYMENT, request.paymentNo())
                    .retrieve().body(ChannelResult.class)));
        } catch (HttpClientErrorException.NotFound notRecorded) {
            return Optional.empty();
        } catch (RestClientException failure) {
            throw new PaymentResultUnknownException("渠道查询结果待确认", failure);
        }
    }

    @Override
    public PaymentGatewayResponse refund(PaymentGatewayRequest request) {
        return post(PAYMENT + "/refund", request, "退款");
    }

    private PaymentGatewayResponse post(String uri, PaymentGatewayRequest request, String operation) {
        try {
            var payload = new ChannelRequest(request.amount().amount(), request.channel().name());
            return toResponse(client.post().uri(uri, request.paymentNo()).body(payload)
                    .retrieve().body(ChannelResult.class));
        } catch (RestClientException failure) {
            throw new PaymentResultUnknownException("渠道" + operation + "结果待确认", failure);
        }
    }

    private PaymentGatewayResponse toResponse(ChannelResult result) {
        if (result == null || result.transactionNo() == null || result.transactionNo().isBlank()) {
            throw new PaymentResultUnknownException("渠道未返回交易流水");
        }
        return PaymentGatewayResponse.success(result.transactionNo());
    }

    private record ChannelRequest(BigDecimal amount, String channel) {
    }

    private record ChannelResult(String transactionNo) {
    }
}
