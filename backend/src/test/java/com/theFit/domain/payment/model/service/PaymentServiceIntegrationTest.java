package com.theFit.domain.payment.model.service;

import com.theFit.domain.order.OrderTestFixtures;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.domain.payment.client.TossPaymentClient;
import com.theFit.domain.payment.client.TossProviderException;
import com.theFit.domain.payment.model.dto.PaymentConfirmRequest;
import com.theFit.domain.payment.model.dto.PaymentPrepareRequest;
import com.theFit.domain.payment.model.dto.PaymentStatus;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;
import com.theFit.domain.product.model.service.ProductImageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "app.payment.toss-secret-key=test_sk_integration-only",
        "app.payment.public-base-url=http://localhost:5173",
        "app.payment.session-cookie-secure=false"
})
class PaymentServiceIntegrationTest {
    @Autowired private PaymentService paymentService;
    @Autowired private PaymentReconciliationService reconciliationService;
    @Autowired private PaymentTransactionService paymentTransactions;
    @Autowired private com.theFit.domain.order.model.service.OrderService orderService;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private TossPaymentClient tossClient;
    @MockitoBean private ProductImageService productImageService;

    @Test
    @DisplayName("모바일 결제 응답은 주문 당시 상품 이미지와 저장된 금액 합계를 반환하고 개인정보는 노출하지 않음")
    void mobileDetailsUseOrderSnapshotAndStoredTotals() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(24000);
        Long optionId = f.createOption(productId, "M", 3, true);
        Long addressId = f.createAddress(memberId);
        String originalImageKey = "musinsa/order-snapshot-" + UUID.randomUUID() + ".jpg";
        f.addPrimaryImage(productId, originalImageKey);

        var order = orderService.create(memberId, direct(optionId, addressId, 1, 24000)).order();
        String currentImageKey = "musinsa/current-product-image.jpg";
        jdbc.update("UPDATE product_images SET image_url = ? WHERE product_id = ?", currentImageKey, productId);
        jdbc.update("UPDATE orders SET total_product_amount = 24000, shipping_fee = 2500, total_amount = 26500 " +
                "WHERE order_id = ?", order.orderId());

        var qr = paymentService.issueQr(memberId, order.orderNumber());
        String token = java.net.URI.create(qr.paymentUrl()).getFragment().substring("token=".length());
        var mobileSession = paymentService.exchangeQr(token);

        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        String paymentKey = "pay_key_mobile_snapshot_" + UUID.randomUUID().toString().replace("-", "");
        when(tossClient.confirm(eq(paymentKey), eq(prepared.orderId()), eq(26500), eq(prepared.paymentRequestId())))
                .thenReturn(done(paymentKey, prepared.orderId(), 26500));
        paymentService.confirm(memberId, null,
                new PaymentConfirmRequest(paymentKey, prepared.orderId(), 26500));

        when(productImageService.resolveImageUrl(originalImageKey)).thenReturn("https://images.example.test/order.jpg");
        var response = paymentService.getMobileDetails(mobileSession.sessionId());

        assertEquals("PAID", response.orderStatus().name());
        assertEquals(24000, response.totalProductAmount());
        assertEquals(2500, response.shippingFee());
        assertEquals(26500, response.totalAmount());
        assertEquals(26500, response.amount());
        assertEquals("https://images.example.test/order.jpg", response.items().getFirst().imageUrl());
        assertEquals(24000, response.items().getFirst().unitPrice());
        assertEquals(24000, response.items().getFirst().totalPrice());
        verify(productImageService).resolveImageUrl(originalImageKey);
        verify(productImageService, never()).resolveImageUrl(currentImageKey);

        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("이미지가 없는 주문 상품도 null 이미지와 결제 금액으로 반환")
    void mobileDetailsRemainAvailableWithoutProductImage() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(18000);
        Long optionId = f.createOption(productId, "FREE", 2, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 18000)).order();
        var qr = paymentService.issueQr(memberId, order.orderNumber());
        String token = java.net.URI.create(qr.paymentUrl()).getFragment().substring("token=".length());
        var mobileSession = paymentService.exchangeQr(token);

        var noImage = paymentService.getMobileDetails(mobileSession.sessionId());
        assertNull(noImage.items().getFirst().imageUrl());
        assertEquals(18000, noImage.totalProductAmount());
        assertEquals(0, noImage.shippingFee());
        assertEquals(18000, noImage.totalAmount());

        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("주문 이미지 URL 발급에 실패해도 모바일 결제 정보를 반환")
    void mobileDetailsRemainAvailableWhenImageResolutionFails() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(18000);
        Long optionId = f.createOption(productId, "FREE", 2, true);
        Long addressId = f.createAddress(memberId);
        String imageKey = "musinsa/unavailable-" + UUID.randomUUID() + ".jpg";
        f.addPrimaryImage(productId, imageKey);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 18000)).order();
        var qr = paymentService.issueQr(memberId, order.orderNumber());
        String token = java.net.URI.create(qr.paymentUrl()).getFragment().substring("token=".length());
        var mobileSession = paymentService.exchangeQr(token);
        when(productImageService.resolveImageUrl(imageKey)).thenThrow(new IllegalStateException("test image failure"));

        var response = paymentService.getMobileDetails(mobileSession.sessionId());

        assertNull(response.items().getFirst().imageUrl());
        assertEquals(18000, response.totalAmount());
        verify(productImageService).resolveImageUrl(imageKey);
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("승인 응답의 서버 검증 후 PAID로 반영하고 재고를 다시 차감하지 않음")
    void confirmsPaymentAndKeepsReservedStock() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(32000);
        Long optionId = f.createOption(productId, "M", 3, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 32000)).order();
        int stockAfterOrderReserve = f.stock(optionId);
        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        String paymentKey = "pay_key_success_" + UUID.randomUUID().toString().replace("-", "");
        when(tossClient.confirm(eq(paymentKey), eq(prepared.orderId()), eq(32000), eq(prepared.paymentRequestId())))
                .thenReturn(done(paymentKey, prepared.orderId(), 32000));

        var result = paymentService.confirm(memberId, null,
                new PaymentConfirmRequest(paymentKey, prepared.orderId(), 32000));

        assertFalse(result.pending());
        assertEquals(PaymentStatus.DONE, result.response().paymentStatus());
        assertEquals("PAID", result.response().orderStatus().name());
        assertEquals(stockAfterOrderReserve, f.stock(optionId));
        assertEquals("카드", orderService.getOrder(memberId, order.orderNumber()).paymentMethod());
        assertEquals("DONE", orderService.getOrder(memberId, order.orderNumber()).paymentStatus());
        assertEquals("PREPARING", jdbc.queryForObject("SELECT delivery_status FROM deliveries WHERE order_id = ?",
                String.class, order.orderId()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM deliveries WHERE order_id = ?",
                Integer.class, order.orderId()));
        verify(tossClient, times(1)).confirm(eq(paymentKey), eq(prepared.orderId()), eq(32000), eq(prepared.paymentRequestId()));
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("응답이 유실된 승인 요청은 UNKNOWN으로 보존하고 PG 조회로 성공 상태를 복구")
    void unknownResultIsReconciledFromProviderQuery() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(15000);
        Long optionId = f.createOption(productId, "L", 4, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 15000)).order();
        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        String paymentKey = "pay_key_lost_" + UUID.randomUUID().toString().replace("-", "");
        when(tossClient.confirm(anyString(), anyString(), anyInt(), anyString()))
                .thenThrow(new TossProviderException(0, false, false, null));

        var result = paymentService.confirm(memberId, null,
                new PaymentConfirmRequest(paymentKey, prepared.orderId(), 15000));

        assertTrue(result.pending());
        assertEquals(PaymentStatus.UNKNOWN, result.response().paymentStatus());
        assertEquals("PAYMENT_PROCESSING", result.response().orderStatus().name());
        assertEquals(3, f.stock(optionId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM deliveries WHERE order_id = ?",
                Integer.class, order.orderId()));
        when(tossClient.findByOrderId(prepared.orderId())).thenReturn(done(paymentKey, prepared.orderId(), 15000));

        Long paymentId = jdbc.queryForObject("SELECT payment_id FROM payments WHERE pg_order_id = ?", Long.class,
                prepared.orderId());
        reconciliationService.reconcileSafely(paymentId);

        assertEquals("PAID", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?", String.class,
                order.orderId()));
        assertEquals("DONE", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?", String.class,
                paymentId));
        assertEquals(3, f.stock(optionId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM deliveries WHERE order_id = ?",
                Integer.class, order.orderId()));
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("PG 조회가 orderId와 paymentKey 모두 404면 같은 멱등키로 안전 재시도")
    void notFoundLookupsReachSafeIdempotentConfirmRetry() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(421040);
        Long optionId = f.createOption(productId, "M", 5, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 421040)).order();
        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        String paymentKey = "pay_key_retry_" + UUID.randomUUID().toString().replace("-", "");
        when(tossClient.confirm(anyString(), anyString(), anyInt(), anyString()))
                .thenThrow(new TossProviderException(0, false, false, null))
                .thenReturn(new TossPaymentResponse("2024-06-01", paymentKey, prepared.orderId(),
                        "THE FIT 상품", "DONE", "간편결제", "KRW", 421040, OffsetDateTime.now()));

        var first = paymentService.confirm(memberId, null,
                new PaymentConfirmRequest(paymentKey, prepared.orderId(), 421040));
        assertTrue(first.pending());

        Long paymentId = jdbc.queryForObject("SELECT payment_id FROM payments WHERE pg_order_id = ?", Long.class,
                prepared.orderId());
        when(tossClient.findByOrderId(prepared.orderId()))
                .thenThrow(new TossProviderException(404, false, true, "NOT_FOUND"));
        when(tossClient.findByPaymentKey(paymentKey))
                .thenThrow(new TossProviderException(404, false, true, "NOT_FOUND"));

        reconciliationService.reconcileSafely(paymentId);

        assertEquals("PAID", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?", String.class,
                order.orderId()));
        assertEquals("DONE", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?", String.class,
                paymentId));
        assertEquals("간편결제", jdbc.queryForObject("SELECT payment_method FROM payments WHERE payment_id = ?",
                String.class, paymentId));
        verify(tossClient, times(2)).confirm(eq(paymentKey), eq(prepared.orderId()), eq(421040),
                eq(prepared.paymentRequestId()));
        assertEquals(4, f.stock(optionId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM deliveries WHERE order_id = ?",
                Integer.class, order.orderId()));
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("PG의 확정된 카드 거절은 PAYMENT_FAILED와 재고 복구를 한 트랜잭션으로 반영")
    void definitiveProviderDeclineRestoresStock() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(8000);
        Long optionId = f.createOption(productId, "FREE", 2, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 8000)).order();
        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        when(tossClient.confirm(anyString(), anyString(), anyInt(), anyString()))
                .thenThrow(new TossProviderException(403, true, false, "REJECT_CARD_PAYMENT"));

        assertThrows(com.theFit.global.exception.BusinessException.class, () -> paymentService.confirm(memberId, null,
                new PaymentConfirmRequest("pay_key_declined", prepared.orderId(), 8000)));

        assertEquals("PAYMENT_FAILED", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                String.class, order.orderId()));
        assertEquals(2, f.stock(optionId));
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("승인 API의 UNAUTHORIZED_KEY는 승인 불가로 확정하고 재고를 복구")
    void unauthorizedProviderKeyIsARejectedApprovalNotAnUnknownResult() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(12000);
        Long optionId = f.createOption(productId, "FREE", 2, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 12000)).order();
        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        String paymentKey = "pay_key_auth_rejected_" + UUID.randomUUID().toString().replace("-", "");
        when(tossClient.confirm(anyString(), anyString(), anyInt(), anyString()))
                .thenThrow(new TossProviderException(401, true, false, "UNAUTHORIZED_KEY"));

        assertThrows(com.theFit.global.exception.BusinessException.class, () -> paymentService.confirm(memberId, null,
                new PaymentConfirmRequest(paymentKey, prepared.orderId(), 12000)));

        assertEquals("PAYMENT_FAILED", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                String.class, order.orderId()));
        assertEquals("FAILED", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?",
                String.class, jdbc.queryForObject("SELECT payment_id FROM payments WHERE pg_order_id = ?", Long.class,
                        prepared.orderId())));
        assertEquals(2, f.stock(optionId));
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("이전 승인 응답이 불명확한 뒤 재시도 인증 오류만으로는 재고를 복구하지 않음")
    void retryAuthenticationFailureDoesNotResolveEarlierAmbiguousApproval() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(19000);
        Long optionId = f.createOption(productId, "M", 2, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 19000)).order();
        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        String paymentKey = "pay_key_retry_auth_" + UUID.randomUUID().toString().replace("-", "");
        when(tossClient.confirm(anyString(), anyString(), anyInt(), anyString()))
                .thenThrow(new TossProviderException(0, false, false, null))
                .thenThrow(new TossProviderException(401, true, false, "UNAUTHORIZED_KEY"));

        var first = paymentService.confirm(memberId, null,
                new PaymentConfirmRequest(paymentKey, prepared.orderId(), 19000));
        assertTrue(first.pending());
        Long paymentId = jdbc.queryForObject("SELECT payment_id FROM payments WHERE pg_order_id = ?", Long.class,
                prepared.orderId());
        when(tossClient.findByOrderId(prepared.orderId()))
                .thenThrow(new TossProviderException(404, false, true, "NOT_FOUND"));
        when(tossClient.findByPaymentKey(paymentKey))
                .thenThrow(new TossProviderException(404, false, true, "NOT_FOUND"));

        reconciliationService.reconcileSafely(paymentId);

        assertEquals("PAYMENT_PROCESSING", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                String.class, order.orderId()));
        assertEquals("UNKNOWN", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?",
                String.class, paymentId));
        assertEquals(1, f.stock(optionId));
        verify(tossClient, times(2)).confirm(anyString(), anyString(), anyInt(), anyString());
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("DONE 응답의 API 버전이 설정과 다르면 승인으로 확정하지 않음")
    void mismatchedProviderApiVersionRemainsUnknownWithoutRestoringStock() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(27000);
        Long optionId = f.createOption(productId, "S", 2, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 27000)).order();
        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        String paymentKey = "pay_key_version_" + UUID.randomUUID().toString().replace("-", "");
        when(tossClient.confirm(eq(paymentKey), eq(prepared.orderId()), eq(27000), eq(prepared.paymentRequestId())))
                .thenReturn(new TossPaymentResponse("2022-06-08", paymentKey, prepared.orderId(),
                        "THE FIT 상품", "DONE", "간편결제", "KRW", 27000, OffsetDateTime.now()));

        var result = paymentService.confirm(memberId, null,
                new PaymentConfirmRequest(paymentKey, prepared.orderId(), 27000));

        assertTrue(result.pending());
        assertEquals("PAYMENT_PROCESSING", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                String.class, order.orderId()));
        assertEquals("UNKNOWN", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?",
                String.class, jdbc.queryForObject("SELECT payment_id FROM payments WHERE pg_order_id = ?", Long.class,
                        prepared.orderId())));
        assertEquals(1, f.stock(optionId));
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("대사 횟수 한도에 도달한 UNKNOWN 결제도 PG 조회만으로 안전하게 복구")
    void manualReviewRechecksCappedUnknownPaymentWithoutResendingApproval() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(24000);
        Long optionId = f.createOption(productId, "L", 3, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 24000)).order();
        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        String paymentKey = "pay_key_manual_review_" + UUID.randomUUID().toString().replace("-", "");
        when(tossClient.confirm(anyString(), anyString(), anyInt(), anyString()))
                .thenThrow(new TossProviderException(0, false, false, null));

        var first = paymentService.confirm(memberId, null,
                new PaymentConfirmRequest(paymentKey, prepared.orderId(), 24000));
        assertTrue(first.pending());
        Long paymentId = jdbc.queryForObject("SELECT payment_id FROM payments WHERE pg_order_id = ?", Long.class,
                prepared.orderId());
        jdbc.update("UPDATE payments SET reconciliation_attempts = 10, " +
                "updated_at = TIMESTAMPADD(SECOND, -120, CURRENT_TIMESTAMP) WHERE payment_id = ?", paymentId);
        when(tossClient.findByOrderId(prepared.orderId()))
                .thenReturn(new TossPaymentResponse("2024-06-01", paymentKey, prepared.orderId(),
                        "THE FIT 상품", "DONE", "간편결제", "KRW", 24000, OffsetDateTime.now()));
        org.mockito.Mockito.clearInvocations(tossClient);

        reconciliationService.recheckManualReviewSafely(paymentId);

        assertEquals("PAID", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?", String.class,
                order.orderId()));
        assertEquals("DONE", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?", String.class,
                paymentId));
        assertEquals("간편결제", jdbc.queryForObject("SELECT payment_method FROM payments WHERE payment_id = ?",
                String.class, paymentId));
        assertEquals(2, f.stock(optionId));
        verify(tossClient, never()).confirm(anyString(), anyString(), anyInt(), anyString());
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("유효한 EXPIRED 응답은 nullable method와 approvedAt을 허용하고 예약 재고를 한 번만 복구")
    void validExpiredProviderResponseRestoresReservedStockExactlyOnce() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(421040);
        Long optionId = f.createOption(productId, "M", 5, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 421040)).order();
        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        String paymentKey = "pay_key_expired_" + UUID.randomUUID().toString().replace("-", "");
        when(tossClient.confirm(anyString(), anyString(), anyInt(), anyString()))
                .thenThrow(new TossProviderException(0, false, false, null));

        var pending = paymentService.confirm(memberId, null,
                new PaymentConfirmRequest(paymentKey, prepared.orderId(), 421040));
        Long paymentId = jdbc.queryForObject("SELECT payment_id FROM payments WHERE pg_order_id = ?", Long.class,
                prepared.orderId());
        var paymentFromMapper = paymentTransactions.findForReconciliation(paymentId);
        assertEquals(prepared.orderId(), paymentFromMapper.getPgOrderId());
        assertEquals(4, f.stock(optionId));
        assertTrue(pending.pending());

        when(tossClient.findByOrderId(prepared.orderId())).thenReturn(new TossPaymentResponse(
                "2024-06-01", null, prepared.orderId(), "THE FIT 상품", "EXPIRED", null, "KRW", 421040, null));
        reconciliationService.reconcileSafely(paymentId);
        reconciliationService.reconcileSafely(paymentId);

        assertEquals("PAYMENT_FAILED", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                String.class, order.orderId()));
        assertEquals("FAILED", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?",
                String.class, paymentId));
        assertEquals(5, f.stock(optionId));
        verify(tossClient, times(1)).findByOrderId(prepared.orderId());
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("EXPIRED 응답의 주문 ID 또는 금액이 다르면 UNKNOWN을 유지하고 재고를 복구하지 않음")
    void invalidExpiredProviderResponseDoesNotRestoreReservedStock() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(421040);
        Long optionId = f.createOption(productId, "M", 5, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(optionId, addressId, 1, 421040)).order();
        var prepared = paymentService.prepare(memberId, null, new PaymentPrepareRequest(order.orderNumber()));
        String paymentKey = "pay_key_expired_mismatch_" + UUID.randomUUID().toString().replace("-", "");
        when(tossClient.confirm(anyString(), anyString(), anyInt(), anyString()))
                .thenThrow(new TossProviderException(0, false, false, null));
        paymentService.confirm(memberId, null,
                new PaymentConfirmRequest(paymentKey, prepared.orderId(), 421040));
        Long paymentId = jdbc.queryForObject("SELECT payment_id FROM payments WHERE pg_order_id = ?", Long.class,
                prepared.orderId());
        when(tossClient.findByOrderId(prepared.orderId())).thenReturn(new TossPaymentResponse(
                "2024-06-01", null, "TFPG_wrong_order", "THE FIT 상품", "EXPIRED", null, "KRW", 421039, null));

        reconciliationService.reconcileSafely(paymentId);

        assertEquals("PAYMENT_PROCESSING", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                String.class, order.orderId()));
        assertEquals("UNKNOWN", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?",
                String.class, paymentId));
        assertEquals(4, f.stock(optionId));
        f.cleanup(memberId, productId);
    }

    private OrderCreateRequest direct(Long optionId, Long addressId, int quantity, int amount) {
        return new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.DIRECT, null,
                List.of(new OrderItemRequest(optionId, quantity)), addressId, null, amount);
    }

    private TossPaymentResponse done(String key, String pgOrderId, int amount) {
        return new TossPaymentResponse("2024-06-01", key, pgOrderId, "THE FIT 상품", "DONE", "카드", "KRW",
                amount, OffsetDateTime.now());
    }
}
