package com.example.dddecommerce.infrastructure.acl;

import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.example.dddecommerce.domain.shared.DomainException;
import com.example.dddecommerce.domain.shared.model.Money;
import com.example.dddecommerce.domain.payment.gateway.PaymentGateway;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayRequest;
import com.example.dddecommerce.domain.payment.gateway.PaymentGatewayResponse;
import com.example.dddecommerce.domain.payment.gateway.PaymentResultUnknownException;
import com.example.dddecommerce.application.observation.TradeTrace;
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
import java.util.function.Supplier;

@Component
@ConditionalOnProperty(name = "app.payment.gateway", havingValue = "http")
public class HttpPaymentGateway implements PaymentGateway {

    private static final String PAYMENT = "/internal/payments/{paymentNo}";
    private static final String PARTIAL_REFUND = PAYMENT + "/partial-refunds/{refundNo}";

    private final RestClient client;
    private final Optional<HttpPaymentProtection> protection;

    public HttpPaymentGateway(
            RestClient.Builder builder,
            @Value("${app.payment.http.base-url:http://127.0.0.1:8091}") String baseUrl,
            @Value("${app.payment.http.connect-timeout-ms:1000}") int connectTimeoutMs,
            @Value("${app.payment.http.read-timeout-ms:5000}") int readTimeoutMs,
            Optional<HttpPaymentProtection> protection) {
        if (readTimeoutMs <= 0) {
            throw new IllegalArgumentException("支付渠道读取超时必须为正数");
        }
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs)).build());
        factory.setReadTimeout(readTimeoutMs);
        this.protection = protection;
        client = builder.baseUrl(baseUrl).requestFactory(factory).requestInterceptor((request, body, execution) -> {
            String traceId = TradeTrace.current();
            if (traceId != null) {
                request.getHeaders().set(TradeTrace.HTTP_HEADER, traceId);
            }
            return execution.execute(request, body);
        }).build();
    }

    @Override
    public PaymentGatewayResponse pay(PaymentGatewayRequest request) {
        return protectedCall(() -> post(PAYMENT, request, "扣款"));
    }

    @Override
    public Optional<PaymentGatewayResponse> query(PaymentGatewayRequest request) {
        return protectedCall(() -> queryChannel(request));
    }

    private Optional<PaymentGatewayResponse> queryChannel(PaymentGatewayRequest request) {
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
        return protectedCall(() -> post(PAYMENT + "/refund", request, "退款"));
    }

    @Override
    public PaymentGatewayResponse refundPart(PaymentGatewayRequest request, String refundNo) {
        return protectedCall(() -> {
            try {
                var payload = new ChannelRequest(request.amount().amount(), request.channel().name(),
                        request.amount().currencyCode());
                return refundResponse(refundNo, client.post().uri(PARTIAL_REFUND, request.paymentNo(), refundNo)
                        .body(payload).retrieve().body(ChannelResult.class));
            } catch (RestClientException failure) {
                throw new PaymentResultUnknownException("部分退款结果待确认", failure);
            }
        });
    }

    @Override
    public Optional<PaymentGatewayResponse> queryRefund(PaymentGatewayRequest request, String refundNo) {
        return protectedCall(() -> {
            try {
                return Optional.of(refundResponse(refundNo,
                        client.get().uri(PARTIAL_REFUND, request.paymentNo(), refundNo)
                                .retrieve().body(ChannelResult.class)));
            } catch (HttpClientErrorException.NotFound missing) {
                return Optional.empty();
            } catch (RestClientException failure) {
                throw new PaymentResultUnknownException("部分退款查询待确认", failure);
            }
        });
    }

    private PaymentGatewayResponse refundResponse(String refundNo, ChannelResult result) {
        if (result == null || !refundNo.equals(result.refundNo())) {
            throw new PaymentResultUnknownException("渠道退款号不一致");
        }
        return toResponse(result);
    }

    private <T> T protectedCall(Supplier<T> request) {
        return protection.isPresent() ? protection.orElseThrow().call(request) : request.get();
    }

    private PaymentGatewayResponse post(String uri, PaymentGatewayRequest request, String operation) {
        try {
            var payload = new ChannelRequest(request.amount().amount(), request.channel().name(), request.amount().currencyCode());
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
        try {
            if (result.amount() == null || result.paymentNo() == null) {
                throw new DomainException("渠道回执缺少金额或支付号");
            }
            return PaymentGatewayResponse.success(result.transactionNo(), result.paymentNo(),
                    Money.of(result.amount(), result.currency()), PaymentChannel.of(result.channel()));
        } catch (DomainException | IllegalArgumentException e) {
            throw new PaymentResultUnknownException("渠道回执金额或身份字段无效", e);
        }
    }

    private record ChannelRequest(BigDecimal amount, String channel, String currency) {
    }

    private record ChannelResult(String transactionNo, String paymentNo, BigDecimal amount, String currency,
                                 String channel, String refundNo) {
    }
}
