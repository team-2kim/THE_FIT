package com.theFit.domain.order.model.service;

import com.theFit.domain.order.OrderTestFixtures;
import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.domain.order.model.dto.OrderCancelRequest;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.domain.payment.client.TossPaymentClient;
import com.theFit.domain.payment.client.TossProviderException;
import com.theFit.domain.payment.model.dto.PaymentStatus;
import com.theFit.domain.payment.model.dto.TossCancelResponse;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;
import com.theFit.domain.payment.model.service.PaymentTransactionService;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = "app.payment.toss-secret-key=test_sk_integration-only")
@Transactional
class OrderCancellationIntegrationTest {
    @Autowired private OrderCancellationService cancellationService;
    @Autowired private PaymentTransactionService paymentTransactions;
    @Autowired private OrderCancellationReconciliationService reconciliationService;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private TossPaymentClient tossClient;

    @Test
    @DisplayName("미결제 주문 취소는 토스 호출 없이 재고를 정확히 한 번 복구")
    void unpaidCancellationRestoresStockOnceWithoutProviderCall() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(12000);
        Long optionId = f.createOption(productId, "M", 5, true);
        Long addressId = f.createAddress(memberId);
        var order = createOrder(memberId, optionId, addressId, 2, 24000);
        assertEquals(3, f.stock(optionId));
        String requestId = UUID.randomUUID().toString();

        var first = cancellationService.cancel(memberId, order.orderNumber(),
                new OrderCancelRequest(requestId, " 단순 변심 "));
        var replay = cancellationService.cancel(memberId, order.orderNumber(),
                new OrderCancelRequest(requestId, "단순 변심"));

        assertEquals("CANCELED", first.orderStatus().name());
        assertEquals("COMPLETED", first.cancellationStatus().name());
        assertEquals(0, first.cancelAmount());
        assertEquals(first, replay);
        assertEquals(5, f.stock(optionId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM order_cancellations WHERE order_id = ?",
                Integer.class, order.orderId()));
        assertEquals("CANCELED", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                String.class, order.orderId()));
        verify(tossClient, never()).cancel(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("결제 완료·배송 준비 주문은 전액 취소하고 결제, 배송 및 재고를 한 번에 반영")
    void paidCancellationCompletesFullProviderRefundAndRestoresStockOnce() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(30000);
        Long optionId = f.createOption(productId, "FREE", 6, true);
        Long addressId = f.createAddress(memberId);
        var order = createOrder(memberId, optionId, addressId, 2, 60000);
        var prepared = paymentTransactions.prepare(memberId, null, order.orderNumber());
        String paymentKey = "pk_cancel_test_" + UUID.randomUUID().toString().replace("-", "");
        var start = paymentTransactions.beginConfirmation(memberId, null, prepared.payment().getPgOrderId(),
                paymentKey, prepared.payment().getAmount());
        paymentTransactions.completeSuccess(start.payment().getPaymentId(), new TossPaymentResponse(
                "2024-06-01", paymentKey, prepared.payment().getPgOrderId(), "THE FIT 테스트 상품", "DONE",
                "카드", "KRW", 60000, OffsetDateTime.now(ZoneOffset.UTC)));
        assertEquals(4, f.stock(optionId));

        String transactionKey = "tx_cancel_" + UUID.randomUUID().toString().replace("-", "");
        TossPaymentResponse canceled = new TossPaymentResponse("2024-06-01", paymentKey,
                prepared.payment().getPgOrderId(), "THE FIT 테스트 상품", "CANCELED", "카드", "KRW", 60000,
                null, 0, transactionKey, List.of(new TossCancelResponse(60000, "단순 변심",
                OffsetDateTime.now(ZoneOffset.UTC), transactionKey, "DONE")));
        when(tossClient.cancel(eq(paymentKey), eq("단순 변심"), anyString())).thenReturn(canceled);
        String requestId = UUID.randomUUID().toString();

        var result = cancellationService.cancel(memberId, order.orderNumber(),
                new OrderCancelRequest(requestId, "단순 변심"));
        var replay = cancellationService.cancel(memberId, order.orderNumber(),
                new OrderCancelRequest(requestId, "단순 변심"));

        assertEquals("CANCELED", result.orderStatus().name());
        assertEquals("COMPLETED", result.cancellationStatus().name());
        assertEquals(60000, result.cancelAmount());
        assertEquals(result, replay);
        assertEquals(6, f.stock(optionId));
        assertEquals("CANCELED", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?",
                String.class, prepared.payment().getPaymentId()));
        assertEquals("CANCELED", jdbc.queryForObject("SELECT delivery_status FROM deliveries WHERE order_id = ?",
                String.class, order.orderId()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM order_cancellations WHERE order_id = ? " +
                "AND cancellation_status = 'COMPLETED' AND pg_transaction_key = ?", Integer.class,
                order.orderId(), transactionKey));
        verify(tossClient, times(1)).cancel(eq(paymentKey), eq("단순 변심"), anyString());
    }

    @Test
    @DisplayName("토스 취소 응답이 불명확하면 주문과 재고를 유지하고 동일 요청 사유 변조를 거절")
    void ambiguousCancellationKeepsStockAndRejectsChangedIdempotentRequest() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(18000);
        Long optionId = f.createOption(productId, "L", 4, true);
        Long addressId = f.createAddress(memberId);
        var order = createOrder(memberId, optionId, addressId, 1, 18000);
        var prepared = paymentTransactions.prepare(memberId, null, order.orderNumber());
        String paymentKey = "pk_unknown_" + UUID.randomUUID().toString().replace("-", "");
        var start = paymentTransactions.beginConfirmation(memberId, null, prepared.payment().getPgOrderId(),
                paymentKey, prepared.payment().getAmount());
        paymentTransactions.completeSuccess(start.payment().getPaymentId(), new TossPaymentResponse(
                "2024-06-01", paymentKey, prepared.payment().getPgOrderId(), "상품", "DONE", "카드", "KRW",
                18000, OffsetDateTime.now(ZoneOffset.UTC)));
        String requestId = UUID.randomUUID().toString();
        when(tossClient.cancel(eq(paymentKey), eq("단순 변심"), anyString()))
                .thenThrow(new TossProviderException(0, false, false, null, "cancel", "ResourceAccessException"));

        var result = cancellationService.cancel(memberId, order.orderNumber(),
                new OrderCancelRequest(requestId, "단순 변심"));
        assertEquals("UNKNOWN", result.cancellationStatus().name());
        assertEquals("CANCEL_PENDING", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                String.class, order.orderId()));
        assertEquals(3, f.stock(optionId));
        BusinessException conflict = assertThrows(BusinessException.class, () -> cancellationService.cancel(
                memberId, order.orderNumber(), new OrderCancelRequest(requestId, "배송지 변경")));
        assertEquals(OrderErrorCode.ORDER_CANCELLATION_REQUEST_CONFLICT, conflict.getErrorCode());
        assertEquals(3, f.stock(optionId));
    }

    @Test
    @DisplayName("대사는 토스 조회에서 전액 취소를 검증한 뒤 재고를 한 번 복구")
    void reconciliationFinalizesConfirmedProviderCancellation() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(21000);
        Long optionId = f.createOption(productId, "S", 5, true);
        Long addressId = f.createAddress(memberId);
        var order = createOrder(memberId, optionId, addressId, 2, 42000);
        var prepared = paymentTransactions.prepare(memberId, null, order.orderNumber());
        String paymentKey = "pk_reconcile_" + UUID.randomUUID().toString().replace("-", "");
        var start = paymentTransactions.beginConfirmation(memberId, null, prepared.payment().getPgOrderId(),
                paymentKey, prepared.payment().getAmount());
        paymentTransactions.completeSuccess(start.payment().getPaymentId(), new TossPaymentResponse(
                "2024-06-01", paymentKey, prepared.payment().getPgOrderId(), "상품", "DONE", "간편결제", "KRW",
                42000, OffsetDateTime.now(ZoneOffset.UTC)));
        when(tossClient.cancel(eq(paymentKey), eq("주문 실수"), anyString()))
                .thenThrow(new TossProviderException(0, false, false, null, "cancel", "ResourceAccessException"));
        var pending = cancellationService.cancel(memberId, order.orderNumber(),
                new OrderCancelRequest(UUID.randomUUID().toString(), "주문 실수"));
        assertEquals("UNKNOWN", pending.cancellationStatus().name());
        Long cancellationId = jdbc.queryForObject("SELECT order_cancellation_id FROM order_cancellations WHERE order_id = ?",
                Long.class, order.orderId());
        jdbc.update("UPDATE order_cancellations SET updated_at = TIMESTAMPADD(SECOND, -120, CURRENT_TIMESTAMP) " +
                "WHERE order_cancellation_id = ?", cancellationId);
        String transactionKey = "tx_reconcile_" + UUID.randomUUID().toString().replace("-", "");
        TossPaymentResponse canceled = new TossPaymentResponse("2024-06-01", paymentKey,
                prepared.payment().getPgOrderId(), "상품", "CANCELED", "간편결제", "KRW", 42000,
                null, 0, transactionKey, List.of(new TossCancelResponse(42000, "주문 실수",
                OffsetDateTime.now(ZoneOffset.UTC), transactionKey, "DONE")));
        when(tossClient.findByPaymentKey(paymentKey)).thenReturn(canceled);

        reconciliationService.reconcileSafely(cancellationId);

        assertEquals(5, f.stock(optionId));
        assertEquals("CANCELED", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                String.class, order.orderId()));
        assertEquals("COMPLETED", jdbc.queryForObject("SELECT cancellation_status FROM order_cancellations " +
                "WHERE order_cancellation_id = ?", String.class, cancellationId));
        verify(tossClient, times(1)).cancel(eq(paymentKey), eq("주문 실수"), anyString());
    }

    private com.theFit.domain.order.model.dto.OrderCreateResponse createOrder(Long memberId, Long optionId,
                                                                               Long addressId, int quantity,
                                                                               int amount) {
        return orderService.create(memberId, new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.DIRECT,
                null, List.of(new OrderItemRequest(optionId, quantity)), addressId, null, amount)).order();
    }

    @Autowired private com.theFit.domain.order.model.service.OrderService orderService;
}
