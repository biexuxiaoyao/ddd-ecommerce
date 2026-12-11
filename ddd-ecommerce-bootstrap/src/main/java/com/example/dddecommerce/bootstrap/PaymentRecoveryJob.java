package com.example.dddecommerce.bootstrap;

import com.example.dddecommerce.application.payment.PaymentApplicationService;
import com.example.dddecommerce.application.payment.PartialRefundService;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 周期扫描未确认支付，多个应用实例共享订单行锁和派发租约。 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "app.payment.recovery.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class PaymentRecoveryJob {

    private final PaymentApplicationService payments;
    private final PartialRefundService partialRefunds;

    @Scheduled(fixedDelayString = "${app.payment.recovery.delay-ms:5000}")
    public void reconcile() {
        payments.recoverDuePayments();
        payments.recoverDueRefunds();
        partialRefunds.recover();
    }
}
