package com.theFit.domain.payment.scheduler;

import com.theFit.domain.payment.model.service.PaymentReconciliationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.payment.reconciliation-enabled", havingValue = "true", matchIfMissing = true)
public class PaymentReconciliationScheduler {
    private final PaymentReconciliationService reconciliationService;

    @Scheduled(fixedDelayString = "${app.payment.reconciliation-interval:30s}",
            initialDelayString = "${app.payment.reconciliation-interval:30s}")
    public void reconcile() {
        try {
            reconciliationService.reconcileBatch();
        } catch (RuntimeException exception) {
            log.error("결제 결과 reconciliation 배치 실행 실패: stage=batch exceptionClass={}",
                    exception.getClass().getSimpleName());
        }
    }
}
