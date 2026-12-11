package com.example.paymentprovider;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;

@RestController
@ConditionalOnProperty(name = "app.provider.statements.enabled", havingValue = "true")
class PaymentStatementController {

    private static final int MAX_BODY_BYTES = 4 * 1024 * 1024;
    private static final Logger log = LoggerFactory.getLogger(PaymentStatementController.class);
    private final ChannelLedger ledger;
    private final ObjectMapper json;
    private final String merchant;
    private final String keyId;
    private final byte[] tokenDigest;
    private final PrivateKey signingKey;

    PaymentStatementController(ChannelLedger ledger, ObjectMapper json,
                               @Value("${app.provider.statements.merchant-id}") String merchant,
                               @Value("${app.provider.statements.key-id}") String keyId,
                               @Value("${app.provider.statements.download-token}") String token,
                               @Value("${app.provider.statements.private-key-file}") String privateKeyFile)
            throws IOException, GeneralSecurityException {
        if (!merchant.matches("[A-Za-z0-9_.-]{1,64}") || !keyId.matches("[A-Za-z0-9_.-]{1,64}")
                || !token.matches("[A-Za-z0-9._~-]{32,256}")) {
            throw new IllegalArgumentException("账单商户、签名密钥编号或下载令牌格式无效");
        }
        this.ledger = ledger;
        this.json = json;
        this.merchant = merchant;
        this.keyId = keyId;
        this.tokenDigest = digest(token);
        String key = Files.readString(Path.of(privateKeyFile)).replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
        this.signingKey = KeyFactory.getInstance("Ed25519")
                .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(key)));
    }

    @GetMapping("/internal/payments/statements/{channel}/{date}")
    ResponseEntity<byte[]> statement(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                     @PathVariable String channel, @PathVariable LocalDate date)
            throws IOException, GeneralSecurityException {
        if (authorization == null || authorization.length() > 263
                || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)
                || !MessageDigest.isEqual(tokenDigest, digest(authorization.substring(7)))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header(HttpHeaders.WWW_AUTHENTICATE, "Bearer").build();
        }
        if (!PaymentProviderController.CHANNELS.contains(channel) || !date.isBefore(LocalDate.now(ZoneOffset.UTC))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "需指定有效渠道和已结束的 UTC 账单日");
        }
        var entries = ledger.statement(channel, date);
        if (entries.size() > 10_000) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "单份实验账单最多一万笔");
        }
        byte[] body = json.writeValueAsBytes(new Statement(channel, date, entries));
        if (body.length > MAX_BODY_BYTES) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "单份实验账单最多 4 MiB");
        }
        var signature = Signature.getInstance("Ed25519");
        signature.initSign(signingKey);
        signature.update(String.join("\n", "ddd-ecommerce-payment-statement-v1", merchant, keyId, channel,
                date.toString(), "").getBytes(StandardCharsets.US_ASCII));
        signature.update(body);
        String encodedSignature = Base64.getUrlEncoder().withoutPadding().encodeToString(signature.sign());
        log.info("渠道账单已签名 channel={} billDate={} rows={} keyId={}", channel, date, entries.size(), keyId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Statement-Merchant", merchant)
                .header("X-Statement-Key-Id", keyId)
                .header("X-Statement-Signature", encodedSignature)
                .body(body);
    }

    private static byte[] digest(String token) throws GeneralSecurityException {
        return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
    }

    private record Statement(String channel, LocalDate date, List<ChannelLedger.StatementRow> entries) {
    }
}
