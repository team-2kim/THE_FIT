package com.theFit.domain.order.model.service;

import com.theFit.domain.order.OrderTestFixtures;
import com.theFit.domain.order.model.dto.OrderCancelRequest;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.domain.payment.client.TossPaymentClient;
import com.theFit.domain.payment.model.dto.TossCancelResponse;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;
import com.theFit.domain.payment.model.service.PaymentTransactionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = "app.payment.toss-secret-key=test_sk_integration-only")
class OrderCancellationConcurrencyIntegrationTest {
    @Autowired private OrderCancellationService cancellationService;
    @Autowired private OrderService orderService;
    @Autowired private PaymentTransactionService paymentTransactions;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private TossPaymentClient tossClient;

    @Test
    @DisplayName("서로 다른 취소 UUID의 동시 요청도 토스 취소와 재고 복구를 한 번만 수행")
    void concurrentDifferentRequestsShareOneProviderCancellation() throws Exception {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbc);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(24000);
        Long optionId = fixtures.createOption(productId, "M", 5, true);
        Long addressId = fixtures.createAddress(memberId);
        var order = orderService.create(memberId, new OrderCreateRequest(UUID.randomUUID().toString(),
                OrderType.DIRECT, null, List.of(new OrderItemRequest(optionId, 2)), addressId, null, 48000)).order();
        var prepared = paymentTransactions.prepare(memberId, null, order.orderNumber());
        String paymentKey = "pk_cancel_race_" + UUID.randomUUID().toString().replace("-", "");
        var confirmation = paymentTransactions.beginConfirmation(memberId, null, prepared.payment().getPgOrderId(),
                paymentKey, prepared.payment().getAmount());
        paymentTransactions.completeSuccess(confirmation.payment().getPaymentId(), new TossPaymentResponse(
                "2024-06-01", paymentKey, prepared.payment().getPgOrderId(), "테스트 상품", "DONE", "카드", "KRW",
                48000, OffsetDateTime.now(ZoneOffset.UTC)));
        assertEquals(3, fixtures.stock(optionId));

        String transactionKey = "tx_cancel_race_" + UUID.randomUUID().toString().replace("-", "");
        TossPaymentResponse providerResult = new TossPaymentResponse("2024-06-01", paymentKey,
                prepared.payment().getPgOrderId(), "테스트 상품", "CANCELED", "카드", "KRW", 48000,
                null, 0, transactionKey, List.of(new TossCancelResponse(48000, "단순 변심",
                OffsetDateTime.now(ZoneOffset.UTC), transactionKey, "DONE")));
        CountDownLatch providerEntered = new CountDownLatch(1);
        CountDownLatch releaseProvider = new CountDownLatch(1);
        when(tossClient.cancel(eq(paymentKey), eq("단순 변심"), anyString())).thenAnswer(invocation -> {
            providerEntered.countDown();
            if (!releaseProvider.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("provider gate timeout");
            return providerResult;
        });

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> first = executor.submit(() -> cancellationService.cancel(memberId, order.orderNumber(),
                    new OrderCancelRequest(UUID.randomUUID().toString(), "단순 변심")));
            assertTrue(providerEntered.await(5, TimeUnit.SECONDS), "첫 요청이 토스 취소 단계에 도달하지 않았습니다.");

            var concurrent = cancellationService.cancel(memberId, order.orderNumber(),
                    new OrderCancelRequest(UUID.randomUUID().toString(), "단순 변심"));
            assertEquals("PROCESSING", concurrent.cancellationStatus().name());
            assertEquals(3, fixtures.stock(optionId), "취소 결과가 확정되기 전 재고를 복구하면 안 됩니다.");

            releaseProvider.countDown();
            first.get(10, TimeUnit.SECONDS);
            assertEquals(5, fixtures.stock(optionId));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM order_cancellations WHERE order_id = ?",
                    Integer.class, order.orderId()));
            assertEquals("CANCELED", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                    String.class, order.orderId()));
            verify(tossClient, times(1)).cancel(eq(paymentKey), eq("단순 변심"), anyString());
        } finally {
            releaseProvider.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
            fixtures.cleanup(memberId, productId);
        }
    }
}
