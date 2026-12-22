package com.theFit.domain.payment.model.service;

import com.theFit.domain.order.OrderTestFixtures;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.domain.payment.model.dto.PaymentConfirmRequest;
import com.theFit.domain.payment.model.dto.PaymentStatus;
import com.theFit.domain.payment.model.dto.TossPaymentResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "app.payment.toss-secret-key=test_sk_integration-only",
        "app.payment.public-base-url=http://localhost:5173",
        "app.payment.session-cookie-secure=false"
})
class PaymentTransactionServiceIntegrationTest {
    @Autowired private PaymentTransactionService paymentTransactions;
    @Autowired private com.theFit.domain.order.model.service.OrderService orderService;
    @Autowired private com.theFit.domain.order.model.service.OrderExpirationService expirationService;
    @Autowired private JdbcTemplate jdbc;

    @Test
    @DisplayName("준비와 승인 완료는 주문 선차감 재고를 추가 차감하지 않고 CART 항목을 정확히 정리")
    void approvalKeepsReservedStockAndDeletesMatchingCartSnapshot() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(12000);
        Long optionId = f.createOption(productId, "M", 5, true);
        Long addressId = f.createAddress(memberId);
        Long cartId = f.createCartItem(memberId, optionId, 2);
        var created = orderService.create(memberId, new OrderCreateRequest(UUID.randomUUID().toString(),
                OrderType.CART, List.of(cartId), null, addressId, null, 24000)).order();
        int reservedStock = f.stock(optionId);

        var prepared = paymentTransactions.prepare(memberId, null, created.orderNumber());
        assertEquals(PaymentStatus.READY, prepared.payment().getPaymentStatus());
        assertEquals(reservedStock, f.stock(optionId));

        var start = paymentTransactions.beginConfirmation(memberId, null, prepared.payment().getPgOrderId(),
                "pay_key_test", prepared.payment().getAmount());
        var pg = done(start.payment().getPaymentKey(), prepared.payment().getPgOrderId(),
                prepared.payment().getAmount());
        var paid = paymentTransactions.completeSuccess(start.payment().getPaymentId(), pg);
        assertEquals("PAID", paid.orderStatus().name());
        assertEquals(PaymentStatus.DONE, paid.paymentStatus());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM deliveries WHERE order_id = ?", Integer.class, created.orderId()));
        assertEquals("PREPARING", jdbc.queryForObject("SELECT delivery_status FROM deliveries WHERE order_id = ?", String.class, created.orderId()));
        assertEquals(reservedStock, f.stock(optionId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM cart_items WHERE cart_item_id = ?", Integer.class, cartId));

        paymentTransactions.completeSuccess(start.payment().getPaymentId(), pg);
        assertEquals(reservedStock, f.stock(optionId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM deliveries WHERE order_id = ?", Integer.class, created.orderId()));
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("결제 실패 확정은 재고를 한 번만 복구하고 주문을 PAYMENT_FAILED로 종료")
    void definitiveFailureRestoresReservedStockOnce() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(10000);
        Long optionId = f.createOption(productId, "FREE", 4, true);
        Long addressId = f.createAddress(memberId);
        var created = orderService.create(memberId, direct(memberId, optionId, addressId, 2, 20000)).order();
        assertEquals(2, f.stock(optionId));
        var prepared = paymentTransactions.prepare(memberId, null, created.orderNumber());
        var start = paymentTransactions.beginConfirmation(memberId, null, prepared.payment().getPgOrderId(),
                "pay_key_failure", prepared.payment().getAmount());

        paymentTransactions.completeFailure(start.payment().getPaymentId(), "TOSS_REJECTED", "결제 승인 실패");
        paymentTransactions.completeFailure(start.payment().getPaymentId(), "TOSS_REJECTED", "결제 승인 실패");
        assertEquals(4, f.stock(optionId));
        assertEquals("PAYMENT_FAILED", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?",
                String.class, created.orderId()));
        assertEquals("FAILED", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?",
                String.class, start.payment().getPaymentId()));
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("결제 승인 요청 동시 실행은 주문 행 잠금으로 한 번만 PROCESSING 전환")
    void concurrentConfirmationEntryHasSingleWinner() throws Exception {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(9000);
        Long optionId = f.createOption(productId, "L", 3, true);
        Long addressId = f.createAddress(memberId);
        var created = orderService.create(memberId, direct(memberId, optionId, addressId, 1, 9000)).order();
        var prepared = paymentTransactions.prepare(memberId, null, created.orderNumber());
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = pool.submit(() -> begin(start, memberId, prepared.payment().getPgOrderId(), "pay_key_same", 9000));
            Future<String> second = pool.submit(() -> begin(start, memberId, prepared.payment().getPgOrderId(), "pay_key_same", 9000));
            start.countDown();
            List<String> results = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter("STARTED"::equals).count());
            assertEquals(1, results.stream().filter("PROCESSING"::equals).count());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM payments WHERE order_id = ?", Integer.class, created.orderId()));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE order_id = ? AND order_status = 'PAYMENT_PROCESSING'",
                    Integer.class, created.orderId()));
        } finally {
            pool.shutdownNow();
            f.cleanup(memberId, productId);
        }
    }

    @Test
    @DisplayName("주문 이후 장바구니 수량이 늘면 승인 후에도 추가 수량을 보존")
    void changedCartQuantityIsPreservedAfterPayment() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(5000);
        Long optionId = f.createOption(productId, "S", 6, true);
        Long addressId = f.createAddress(memberId);
        Long cartId = f.createCartItem(memberId, optionId, 2);
        var created = orderService.create(memberId, new OrderCreateRequest(UUID.randomUUID().toString(),
                OrderType.CART, List.of(cartId), null, addressId, null, 10000)).order();
        var payment = paymentTransactions.prepare(memberId, null, created.orderNumber()).payment();
        var started = paymentTransactions.beginConfirmation(memberId, null, payment.getPgOrderId(), "pay_key_changed", 10000);
        jdbc.update("UPDATE cart_items SET quantity = 3 WHERE cart_item_id = ?", cartId);

        paymentTransactions.completeSuccess(started.payment().getPaymentId(),
                done("pay_key_changed", payment.getPgOrderId(), 10000));
        assertEquals(3, jdbc.queryForObject("SELECT quantity FROM cart_items WHERE cart_item_id = ?", Integer.class, cartId));
        f.cleanup(memberId, productId);
    }

    @Test
    @DisplayName("결제 준비만 된 주문이 만료되면 READY 결제와 예약 재고를 함께 종료·복구")
    void expirationClosesReadyAttemptAndRestoresReservation() {
        OrderTestFixtures f = new OrderTestFixtures(jdbc);
        Long memberId = f.createMember();
        Long productId = f.createProduct(7000);
        Long optionId = f.createOption(productId, "XL", 3, true);
        Long addressId = f.createAddress(memberId);
        var order = orderService.create(memberId, direct(memberId, optionId, addressId, 2, 14000)).order();
        var payment = paymentTransactions.prepare(memberId, null, order.orderNumber()).payment();
        assertEquals(1, f.stock(optionId));
        jdbc.update("UPDATE orders SET payment_expires_at = TIMESTAMPADD(SECOND, -1, CURRENT_TIMESTAMP) WHERE order_id = ?",
                order.orderId());

        assertTrue(expirationService.expireOrder(order.orderId()));
        assertEquals(3, f.stock(optionId));
        assertEquals("EXPIRED", jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id = ?", String.class,
                order.orderId()));
        assertEquals("EXPIRED", jdbc.queryForObject("SELECT payment_status FROM payments WHERE payment_id = ?", String.class,
                payment.getPaymentId()));
        assertFalse(expirationService.expireOrder(order.orderId()));
        assertEquals(3, f.stock(optionId));
        f.cleanup(memberId, productId);
    }

    private String begin(CountDownLatch latch, Long memberId, String pgOrderId, String key, int amount) throws Exception {
        latch.await();
        try {
            var result = paymentTransactions.beginConfirmation(memberId, null, pgOrderId, key, amount);
            return result.alreadyProcessing() ? "PROCESSING" : "STARTED";
        } catch (RuntimeException exception) {
            return exception.getClass().getSimpleName();
        }
    }

    private OrderCreateRequest direct(Long memberId, Long optionId, Long addressId, int quantity, int amount) {
        return new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.DIRECT, null,
                List.of(new OrderItemRequest(optionId, quantity)), addressId, null, amount);
    }

    private TossPaymentResponse done(String key, String pgOrderId, int amount) {
        return new TossPaymentResponse("2024-06-01", key, pgOrderId, "THE FIT 상품", "DONE", "카드", "KRW",
                amount, OffsetDateTime.now());
    }
}
