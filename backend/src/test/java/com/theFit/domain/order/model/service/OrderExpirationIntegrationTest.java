package com.theFit.domain.order.model.service;

import com.theFit.domain.order.OrderTestFixtures;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderStatus;
import com.theFit.domain.order.model.dto.OrderType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class OrderExpirationIntegrationTest {

    private static final String RESTORE_FAILURE_TRIGGER = "test_order_restore_failure";

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderExpirationService expirationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("동시 만료 처리 중 주문 상태 전이와 재고 복구는 한 번만 수행")
    void duplicateExpirationRestoresInventoryOnce() throws Exception {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(6000);
        Long optionId = fixtures.createOption(productId, "M", 1, true);
        Long addressId = fixtures.createAddress(memberId);
        try {
            var order = createOrder(memberId, addressId, List.of(new OrderItemRequest(optionId, 1)), 6000);
            expireAt(order.order().orderId(), "-1 SECOND");

            List<Boolean> results = race(
                    () -> expirationService.expireOrder(order.order().orderId()),
                    () -> expirationService.expireOrder(order.order().orderId())
            );

            assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
            assertEquals(1, fixtures.stock(optionId));
            assertEquals(OrderStatus.EXPIRED, orderService.getStatus(memberId, order.order().orderNumber()).orderStatus());
        } finally {
            fixtures.cleanup(memberId, productId);
        }
    }

    @Test
    @DisplayName("결제 진입과 만료가 경쟁하면 결제 대기 상태 전이 중 하나만 성립")
    void expirationAndPaymentEntryAreSerializedOnOrderRow() throws Exception {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(6000);
        Long optionId = fixtures.createOption(productId, "M", 2, true);
        Long addressId = fixtures.createAddress(memberId);
        try {
            var order = createOrder(memberId, addressId, List.of(new OrderItemRequest(optionId, 1)), 6000);
            expireAt(order.order().orderId(), "+60 SECOND");

            List<Boolean> results = race(
                    () -> expirationService.expireOrder(order.order().orderId()),
                    () -> expirationService.beginPaymentProcessing(order.order().orderId())
            );

            assertFalse(results.get(0));
            assertTrue(results.get(1));
            assertEquals(OrderStatus.PAYMENT_PROCESSING,
                    orderService.getStatus(memberId, order.order().orderNumber()).orderStatus());
            assertEquals(1, fixtures.stock(optionId));
        } finally {
            fixtures.cleanup(memberId, productId);
        }
    }

    @Test
    @DisplayName("주문 상세 INSERT 후 SQL 오류가 발생하면 주문과 전체 재고 차감이 롤백")
    void orderItemSqlFailureRollsBackOrderAndEveryStockChange() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(6000);
        Long firstOption = fixtures.createOption(productId, "S", 5, true);
        Long secondOption = fixtures.createOption(productId, "M", 5, true);
        Long addressId = fixtures.createAddress(memberId);
        String triggerName = "test_order_item_insert_failure";
        try {
            jdbcTemplate.execute("CREATE TRIGGER " + triggerName + " BEFORE INSERT ON order_items " +
                    "FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'forced order item failure'");
            OrderCreateRequest request = direct(List.of(new OrderItemRequest(firstOption, 1),
                    new OrderItemRequest(secondOption, 1)), addressId, 12000);

            assertThrows(RuntimeException.class, () -> orderService.create(memberId, request));
            assertEquals(0, fixtures.orderCount(memberId));
            assertEquals(5, fixtures.stock(firstOption));
            assertEquals(5, fixtures.stock(secondOption));
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS " + triggerName);
            fixtures.cleanup(memberId, productId);
        }
    }

    @Test
    @DisplayName("두 번째 옵션 재고 복구 SQL 실패 시 앞선 복구와 만료 상태도 함께 롤백")
    void inventoryRestoreFailureRollsBackEarlierRestoreAndStatus() {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(6000);
        Long firstOption = fixtures.createOption(productId, "S", 5, true);
        Long secondOption = fixtures.createOption(productId, "M", 5, true);
        Long addressId = fixtures.createAddress(memberId);
        try {
            var order = createOrder(memberId, addressId, List.of(new OrderItemRequest(firstOption, 1),
                    new OrderItemRequest(secondOption, 1)), 12000);
            assertEquals(4, fixtures.stock(firstOption));
            assertEquals(4, fixtures.stock(secondOption));
            expireAt(order.order().orderId(), "-1 SECOND");
            jdbcTemplate.execute("CREATE TRIGGER " + RESTORE_FAILURE_TRIGGER + " BEFORE UPDATE ON product_options " +
                    "FOR EACH ROW BEGIN IF OLD.product_option_id = " + secondOption +
                    " THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'forced inventory restore failure'; END IF; END");

            assertThrows(RuntimeException.class, () -> expirationService.expireOrder(order.order().orderId()));
            assertEquals(OrderStatus.PENDING_PAYMENT,
                    orderService.getStatus(memberId, order.order().orderNumber()).orderStatus());
            assertEquals(4, fixtures.stock(firstOption));
            assertEquals(4, fixtures.stock(secondOption));
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS " + RESTORE_FAILURE_TRIGGER);
            fixtures.cleanup(memberId, productId);
        }
    }

    private com.theFit.domain.order.model.dto.OrderCreateResult createOrder(
            Long memberId, Long addressId, List<OrderItemRequest> items, int amount
    ) {
        return orderService.create(memberId, direct(items, addressId, amount));
    }

    private static OrderCreateRequest direct(List<OrderItemRequest> items, Long addressId, int amount) {
        return new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.DIRECT, null,
                items, addressId, null, amount);
    }

    private void expireAt(Long orderId, String interval) {
        jdbcTemplate.update("UPDATE orders SET payment_expires_at = DATE_ADD(CURRENT_TIMESTAMP, INTERVAL " +
                interval + ") WHERE order_id = ?", orderId);
    }

    private static <T> List<T> race(Callable<T> first, Callable<T> second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<T> a = executor.submit(() -> runAfterGate(first, ready, start));
            Future<T> b = executor.submit(() -> runAfterGate(second, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private static <T> T runAfterGate(Callable<T> task, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        assertTrue(start.await(5, TimeUnit.SECONDS));
        return task.call();
    }
}
