package com.example.dddecommerce.bootstrap;

import com.example.dddecommerce.application.observation.TradeTrace;
import com.example.dddecommerce.application.payment.PaymentStatementReconciliation;
import com.example.dddecommerce.domain.payment.PaymentChannel;
import com.example.dddecommerce.infrastructure.acl.SignedPaymentStatements;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
@Profile("payment-statements")
@Slf4j
class PaymentStatementImport implements ApplicationRunner {

    private final PaymentStatementReconciliation reconciliation;
    private final SignedPaymentStatements source;
    private final Environment environment;
    private final PaymentChannel channel;
    private final LocalDate date;

    PaymentStatementImport(PaymentStatementReconciliation reconciliation, SignedPaymentStatements source, Environment environment,
                           @Value("${app.reconciliation.channel}") String channel,
                           @Value("${app.reconciliation.date}") String date) {
        this.reconciliation = reconciliation;
        this.source = source;
        this.environment = environment;
        this.channel = PaymentChannel.of(channel);
        this.date = LocalDate.parse(date);
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!environment.matchesProfiles("postgres")
                || !"none".equals(environment.getProperty("spring.main.web-application-type"))) {
            throw new IllegalStateException("账单导入须使用 PostgreSQL 和非 Web 模式");
        }
        try (var ignored = TradeTrace.open(null)) {
            var report = reconciliation.reconcile(source.load(channel, date));
            log.info("已验签的渠道账单完成核对 batchId={} channelRows={} matched={} differences={}",
                    report.batchId(), report.channelRows(), report.matched(), report.differences());
        }
    }
}
