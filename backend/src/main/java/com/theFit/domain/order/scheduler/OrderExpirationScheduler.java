package com.theFit.domain.order.scheduler;

import com.theFit.domain.order.model.dao.OrderDao;
import com.theFit.domain.order.model.service.OrderExpirationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderExpirationScheduler {

    private final OrderDao orderDao;
    private final OrderExpirationService orderExpirationService;

    @Value("${app.order.expiration-batch-size:100}")
    private int batchSize;

    @Scheduled(fixedDelayString = "${app.order.expiration-interval:30s}")
    public void expirePendingOrders() {
        int limit = Math.max(1, batchSize);
        for (Long orderId : orderDao.findExpiredOrderIds(limit)) {
            try {
                orderExpirationService.expireOrder(orderId);
            } catch (RuntimeException exception) {
                log.warn("주문 결제 만료 처리 실패. orderId={}", orderId, exception);
            }
        }
    }
}
