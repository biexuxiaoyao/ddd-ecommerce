package com.example.dddecommerce.infrastructure.acl;

import com.example.dddecommerce.application.observation.TradeTrace;
import com.example.dddecommerce.application.payment.PaymentStatement;
import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.util.Base64;

@Component
@Profile("payment-statements")
public class SignedPaymentStatements {

    private static final int MAX_BODY_BYTES = 4 * 1024 * 1024;
    private final ObjectReader statementReader;
    private final String merchant;
    private final String keyId;
    private final PublicKey publicKey;
    private final URI provider;
    private final String token;
    private final String file;
    private final String signatureFile;

    SignedPaymentStatements(ObjectMapper json,
                            @Value("${app.reconciliation.merchant-id}") String merchant,
                            @Value("${app.reconciliation.key-id}") String keyId,
                            @Value("${app.reconciliation.public-key-file}") String keyFile,
                            @Value("${app.reconciliation.provider-url:}") String providerUrl,
                            @Value("${app.reconciliation.download-token:}") String token,
                            @Value("${app.reconciliation.file:}") String file,
                            @Value("${app.reconciliation.signature-file:}") String signatureFile)
            throws IOException, GeneralSecurityException {
        if (!merchant.matches("[A-Za-z0-9_.-]{1,64}") || !keyId.matches("[A-Za-z0-9_.-]{1,64}")) {
            throw new IllegalArgumentException("账单商户或签名密钥编号格式无效");
        }
        if (providerUrl.isBlank()) {
            if (file.isBlank() || signatureFile.isBlank()) {
                throw new IllegalArgumentException("离线导入必须同时提供账单和签名文件");
            }
            this.provider = null;
        } else {
            if (!file.isBlank() || !signatureFile.isBlank() || !token.matches("[A-Za-z0-9._~-]{32,256}")) {
                throw new IllegalArgumentException("在线导入需要下载令牌，且不能同时指定离线文件");
            }
            this.provider = providerUri(providerUrl);
        }
        this.statementReader = json.readerFor(PaymentStatement.class)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
        this.merchant = merchant;
        this.keyId = keyId;
        this.token = token;
        this.file = file;
        this.signatureFile = signatureFile;
        String key = Files.readString(Path.of(keyFile)).replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "").replaceAll("\\s", "");
        this.publicKey = KeyFactory.getInstance("Ed25519")
                .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(key)));
    }

    public PaymentStatement load(PaymentChannel channel, LocalDate date) throws IOException, GeneralSecurityException {
        var signed = provider == null ? readFiles() : download(channel, date);
        verify(channel, date, signed);
        PaymentStatement statement = statementReader.readValue(signed.body());
        if (statement == null || statement.channel() != channel || !statement.date().equals(date)) {
            throw new IllegalArgumentException("账单渠道或日期与本次导入参数不符");
        }
        return statement;
    }

    private SignedBody readFiles() throws IOException {
        try (var body = Files.newInputStream(Path.of(file)); var signature = Files.newInputStream(Path.of(signatureFile))) {
            return new SignedBody(readBounded(body, MAX_BODY_BYTES),
                    new String(readBounded(signature, 256), StandardCharsets.US_ASCII).strip());
        }
    }

    private SignedBody download(PaymentChannel channel, LocalDate date) throws IOException {
        var uri = provider.resolve("/internal/payments/statements/" + channel.name() + "/" + date);
        var connection = (HttpURLConnection) uri.toURL().openConnection(Proxy.NO_PROXY);
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(2_000);
        connection.setReadTimeout(10_000);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("Accept", "application/json");
        String trace = TradeTrace.current();
        if (trace != null) {
            connection.setRequestProperty(TradeTrace.HTTP_HEADER, trace);
        }
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("渠道账单下载失败，HTTP " + status);
            }
            if (!merchant.equals(connection.getHeaderField("X-Statement-Merchant"))
                    || !keyId.equals(connection.getHeaderField("X-Statement-Key-Id"))) {
                throw new IOException("渠道账单的商户或签名密钥编号与配置不符");
            }
            if (connection.getContentLengthLong() > MAX_BODY_BYTES) {
                throw new IOException("账单文件超过大小限制");
            }
            try (var body = connection.getInputStream()) {
                return new SignedBody(readBounded(body, MAX_BODY_BYTES), connection.getHeaderField("X-Statement-Signature"));
            }
        } finally {
            connection.disconnect();
        }
    }

    private void verify(PaymentChannel channel, LocalDate date, SignedBody signed) throws GeneralSecurityException {
        if (signed.signature() == null || !signed.signature().matches("[A-Za-z0-9_-]{86}")) {
            throw new GeneralSecurityException("渠道账单缺少有效签名");
        }
        var signature = Signature.getInstance("Ed25519");
        signature.initVerify(publicKey);
        signature.update(String.join("\n", "ddd-ecommerce-payment-statement-v1", merchant, keyId, channel.name(),
                date.toString(), "").getBytes(StandardCharsets.US_ASCII));
        signature.update(signed.body());
        if (!signature.verify(Base64.getUrlDecoder().decode(signed.signature()))) {
            throw new GeneralSecurityException("渠道账单签名验证失败");
        }
    }

    private static byte[] readBounded(InputStream stream, int limit) throws IOException {
        byte[] content = stream.readNBytes(limit + 1);
        if (content.length > limit) {
            throw new IOException("账单文件或签名超过大小限制");
        }
        return content;
    }

    private static URI providerUri(String value) {
        var uri = URI.create(value);
        String host = uri.getHost();
        String path = uri.getRawPath();
        boolean loopback = "127.0.0.1".equals(host) || "[::1]".equals(host);
        boolean approvedScheme = "https".equals(uri.getScheme()) || ("http".equals(uri.getScheme()) && loopback);
        if (!approvedScheme || host == null || uri.getUserInfo() != null || uri.getRawQuery() != null
                || uri.getRawFragment() != null || (!"".equals(path) && !"/".equals(path))) {
            throw new IllegalArgumentException("账单渠道地址需使用 HTTPS，或使用本机回环地址进行 HTTP 实验");
        }
        return uri;
    }

    private record SignedBody(byte[] body, String signature) {}
}
