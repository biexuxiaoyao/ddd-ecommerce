package com.example.dddecommerce.infrastructure.acl;

import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.LocalDate;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SignedPaymentStatementsTest {

    private static final LocalDate DATE = LocalDate.of(2025, 2, 4);
    private static final String MERCHANT = "merchant-fixture";
    private static final String KEY_ID = "key-fixture";
    private static final String BILL = """
            {"channel":"ALIPAY","date":"2025-02-04","entries":[
             {"kind":"CAPTURE","referenceNo":"PAY-1","paymentNo":"PAY-1","transactionNo":"TX-1",
              "amount":1.234,"currency":"KWD","occurredAt":"2025-02-04T23:59:59Z"}]}
            """;

    @TempDir
    private Path workspace;
    private Path keyFile;
    private Path billFile;
    private Path signatureFile;
    private KeyPair keyPair;
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

    @BeforeEach
    void files() throws Exception {
        keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        keyFile = workspace.resolve("public.pem");
        billFile = workspace.resolve("bill.json");
        signatureFile = workspace.resolve("bill.sig");
        Files.writeString(keyFile, Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded()));
        writeSigned(BILL);
    }

    @Test
    void 验证原始报文并拒绝篡改金额() throws Exception {
        var statements = offline(MERCHANT, KEY_ID);
        var result = statements.load(PaymentChannel.ALIPAY, DATE);
        assertThat(result.entries().get(0).money().minorUnits()).isEqualTo(1234);

        Files.writeString(billFile, BILL.replace("1.234", "1.235"));
        assertThatThrownBy(() -> statements.load(PaymentChannel.ALIPAY, DATE))
                .isInstanceOf(GeneralSecurityException.class).hasMessageContaining("签名验证失败");
    }

    @Test
    void 同一签名不能挪到其他日期渠道商户或密钥编号() throws Exception {
        assertThatThrownBy(() -> offline(MERCHANT, KEY_ID).load(PaymentChannel.ALIPAY, DATE.plusDays(1)))
                .isInstanceOf(GeneralSecurityException.class);
        assertThatThrownBy(() -> offline(MERCHANT, KEY_ID).load(PaymentChannel.UNION_PAY, DATE))
                .isInstanceOf(GeneralSecurityException.class);
        assertThatThrownBy(() -> offline("other-merchant", KEY_ID).load(PaymentChannel.ALIPAY, DATE))
                .isInstanceOf(GeneralSecurityException.class);
        assertThatThrownBy(() -> offline(MERCHANT, "other-key-id").load(PaymentChannel.ALIPAY, DATE))
                .isInstanceOf(GeneralSecurityException.class);
    }

    @Test
    void 验签通过也要校验账单正文的渠道日期及JSON键() throws Exception {
        writeSigned(BILL.replace("2025-02-04", "2025-02-03"));
        assertThatThrownBy(() -> offline(MERCHANT, KEY_ID).load(PaymentChannel.ALIPAY, DATE))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("账单渠道或日期");
        writeSigned(BILL.replace("\"channel\":\"ALIPAY\"", "\"channel\":\"ALIPAY\",\"channel\":\"ALIPAY\""));
        assertThatThrownBy(() -> offline(MERCHANT, KEY_ID).load(PaymentChannel.ALIPAY, DATE))
                .isInstanceOf(com.fasterxml.jackson.core.JsonParseException.class).hasMessageContaining("Duplicate field");
    }

    @Test
    void 明文连接只允许回环且离线必须附验签文件() {
        assertThatThrownBy(() -> new SignedPaymentStatements(json, MERCHANT, KEY_ID, keyFile.toString(),
                "http://192.0.2.1:8080", "fixture-token-for-statement-download", "", ""))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("HTTPS");
        assertThatThrownBy(() -> new SignedPaymentStatements(json, MERCHANT, KEY_ID, keyFile.toString(),
                "", "", billFile.toString(), ""))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("签名文件");
    }

    private SignedPaymentStatements offline(String merchant, String keyId) throws Exception {
        return new SignedPaymentStatements(json, merchant, keyId, keyFile.toString(), "", "",
                billFile.toString(), signatureFile.toString());
    }

    private void writeSigned(String body) throws Exception {
        var signer = Signature.getInstance("Ed25519");
        signer.initSign(keyPair.getPrivate());
        signer.update(("ddd-ecommerce-payment-statement-v1\n" + MERCHANT + "\n" + KEY_ID + "\nALIPAY\n"
                + DATE + "\n").getBytes(StandardCharsets.US_ASCII));
        signer.update(body.getBytes(StandardCharsets.UTF_8));
        Files.writeString(billFile, body);
        Files.writeString(signatureFile, Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign()));
    }
}
