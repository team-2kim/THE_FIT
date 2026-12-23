package com.theFit.domain.order.scheduler;

import com.theFit.domain.order.model.service.OrderCancellationReconciliationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderCancellationReconciliationScheduler {
    private final OrderCancellationReconciliationService reconciliationService;

    @Scheduled(fixedDelayString = "${app.payment.reconciliation-interval:30s}")
    public void reconcile() {
        try {
            reconciliationService.reconcileBatch();
        } catch (RuntimeException exception) {
            log.error("Order cancellation reconciliation batch failed: exceptionClass={}",
                    exception.getClass().getSimpleName());
        }
    }
}
