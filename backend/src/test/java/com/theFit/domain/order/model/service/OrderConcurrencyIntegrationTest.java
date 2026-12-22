package com.theFit.domain.order.model.service;

import com.theFit.domain.cart.exception.CartErrorCode;
import com.theFit.domain.cart.model.dto.CartItemUpdateRequest;
import com.theFit.domain.cart.model.service.CartService;
import com.theFit.domain.order.OrderTestFixtures;
import com.theFit.domain.order.exception.OrderErrorCode;
import com.theFit.domain.order.model.dto.OrderCreateRequest;
import com.theFit.domain.order.model.dto.OrderItemRequest;
import com.theFit.domain.order.model.dto.OrderType;
import com.theFit.global.exception.BusinessException;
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
class OrderConcurrencyIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private CartService cartService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("재고 1개를 두 회원이 동시 주문하면 한 주문만 재고를 확보")
    void onlyOneMemberCanReserveLastUnit() throws Exception {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long firstMember = fixtures.createMember();
        Long secondMember = fixtures.createMember();
        Long productId = fixtures.createProduct(12000);
        Long optionId = fixtures.createOption(productId, "M", 1, true);
        Long firstAddress = fixtures.createAddress(firstMember);
        Long secondAddress = fixtures.createAddress(secondMember);
        try {
            List<Attempt<com.theFit.domain.order.model.dto.OrderCreateResult>> attempts = race(
                    () -> orderService.create(firstMember, direct(UUID.randomUUID(), optionId, firstAddress, 1, 12000)),
                    () -> orderService.create(secondMember, direct(UUID.randomUUID(), optionId, secondAddress, 1, 12000))
            );

            assertEquals(1, attempts.stream().filter(Attempt::succeeded).count());
            Attempt<?> failure = attempts.stream().filter(attempt -> !attempt.succeeded()).findFirst().orElseThrow();
            assertInstanceOf(BusinessException.class, failure.error());
            assertEquals(CartErrorCode.PRODUCT_OUT_OF_STOCK,
                    ((BusinessException) failure.error()).getErrorCode());
            assertEquals(0, fixtures.stock(optionId));
            assertEquals(1, fixtures.orderCount(firstMember) + fixtures.orderCount(secondMember));
        } finally {
            fixtures.cleanupMembers(firstMember, secondMember, productId);
        }
    }

    @Test
    @DisplayName("같은 회원과 멱등 키로 동시 주문해도 주문 한 건 및 재고 차감 한 번")
    void concurrentIdempotencyKeyReturnsSameOrder() throws Exception {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(8000);
        Long optionId = fixtures.createOption(productId, "FREE", 3, true);
        Long addressId = fixtures.createAddress(memberId);
        UUID requestId = UUID.randomUUID();
        OrderCreateRequest request = direct(requestId, optionId, addressId, 1, 8000);
        try {
            List<Attempt<com.theFit.domain.order.model.dto.OrderCreateResult>> attempts = race(
                    () -> orderService.create(memberId, request),
                    () -> orderService.create(memberId, request)
            );

            assertTrue(attempts.stream().allMatch(Attempt::succeeded));
            var first = attempts.get(0).value().order();
            var second = attempts.get(1).value().order();
            assertEquals(first.orderId(), second.orderId());
            assertEquals(first.orderNumber(), second.orderNumber());
            assertEquals(1, fixtures.orderCount(memberId));
            assertEquals(2, fixtures.stock(optionId));
        } finally {
            fixtures.cleanup(memberId, productId);
        }
    }

    @Test
    @DisplayName("반대 순서의 다중 옵션 요청은 옵션 및 상품 ID 순으로 잠가 모두 완료")
    void reverseMultiOptionRequestsDoNotDeadlock() throws Exception {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long firstMember = fixtures.createMember();
        Long secondMember = fixtures.createMember();
        Long firstProduct = fixtures.createProduct(7000);
        Long secondProduct = fixtures.createProduct(9000);
        Long firstOption = fixtures.createOption(firstProduct, "S", 4, true);
        Long secondOption = fixtures.createOption(secondProduct, "M", 4, true);
        Long firstAddress = fixtures.createAddress(firstMember);
        Long secondAddress = fixtures.createAddress(secondMember);
        OrderCreateRequest forward = new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.DIRECT,
                null, List.of(new OrderItemRequest(firstOption, 1), new OrderItemRequest(secondOption, 1)),
                firstAddress, null, 16000);
        OrderCreateRequest reverse = new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.DIRECT,
                null, List.of(new OrderItemRequest(secondOption, 1), new OrderItemRequest(firstOption, 1)),
                secondAddress, null, 16000);
        try {
            List<Attempt<com.theFit.domain.order.model.dto.OrderCreateResult>> attempts = race(
                    () -> orderService.create(firstMember, forward),
                    () -> orderService.create(secondMember, reverse)
            );

            assertTrue(attempts.stream().allMatch(Attempt::succeeded),
                    () -> attempts.toString());
            assertEquals(2, fixtures.stock(firstOption));
            assertEquals(2, fixtures.stock(secondOption));
            assertEquals(1, fixtures.orderCount(firstMember));
            assertEquals(1, fixtures.orderCount(secondMember));
        } finally {
            fixtures.cleanupMembers(firstMember, secondMember, firstProduct);
            jdbcTemplate.update("DELETE FROM product_options WHERE product_id = ?", secondProduct);
            jdbcTemplate.update("DELETE FROM products WHERE product_id = ?", secondProduct);
        }
    }

    @Test
    @DisplayName("주문과 장바구니 수량 변경 경쟁은 잠금 후 확정된 수량 기준으로 처리")
    void orderAndCartQuantityUpdateUseCommittedQuantity() throws Exception {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(5000);
        Long optionId = fixtures.createOption(productId, "L", 4, true);
        Long addressId = fixtures.createAddress(memberId);
        Long cartItemId = fixtures.createCartItem(memberId, optionId, 1);
        OrderCreateRequest request = new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.CART,
                List.of(cartItemId), null, addressId, null, 5000);
        try {
            List<Attempt<Object>> attempts = race(
                    () -> orderService.create(memberId, request),
                    () -> cartService.updateQuantity(memberId, cartItemId, new CartItemUpdateRequest(2))
            );

            Attempt<Object> orderAttempt = attempts.get(0);
            assertTrue(attempts.get(1).succeeded(), () -> attempts.toString());
            List<Integer> orderedQuantities = jdbcTemplate.queryForList(
                    "SELECT quantity FROM order_items WHERE source_cart_item_id = ?", Integer.class, cartItemId
            );
            if (orderAttempt.succeeded()) {
                assertEquals(List.of(1), orderedQuantities);
                assertEquals(3, fixtures.stock(optionId));
            } else {
                assertTrue(orderedQuantities.isEmpty());
                assertInstanceOf(BusinessException.class, orderAttempt.error());
                assertEquals(OrderErrorCode.ORDER_TOTAL_CHANGED,
                        ((BusinessException) orderAttempt.error()).getErrorCode());
                assertEquals(4, fixtures.stock(optionId));
            }
            assertEquals(2, jdbcTemplate.queryForObject(
                    "SELECT quantity FROM cart_items WHERE cart_item_id = ?", Integer.class, cartItemId
            ));
        } finally {
            fixtures.cleanup(memberId, productId);
        }
    }

    @Test
    @DisplayName("주문과 장바구니 삭제 경쟁은 주문 전부 또는 삭제 전부 중 한 상태로 끝남")
    void orderAndCartDeleteDoNotCreatePartialOrder() throws Exception {
        OrderTestFixtures fixtures = new OrderTestFixtures(jdbcTemplate);
        Long memberId = fixtures.createMember();
        Long productId = fixtures.createProduct(5000);
        Long optionId = fixtures.createOption(productId, "L", 4, true);
        Long addressId = fixtures.createAddress(memberId);
        Long cartItemId = fixtures.createCartItem(memberId, optionId, 1);
        OrderCreateRequest request = new OrderCreateRequest(UUID.randomUUID().toString(), OrderType.CART,
                List.of(cartItemId), null, addressId, null, 5000);
        try {
            List<Attempt<Object>> attempts = race(
                    () -> orderService.create(memberId, request),
                    () -> {
                        cartService.deleteItem(memberId, cartItemId);
                        return Boolean.TRUE;
                    }
            );

            assertTrue(attempts.get(1).succeeded());
            Integer orderCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM orders WHERE member_id = ?", Integer.class, memberId
            );
            Integer cartCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM cart_items WHERE cart_item_id = ?", Integer.class, cartItemId
            );
            if (orderCount == 1) {
                assertEquals(0, cartCount);
                assertEquals(1, jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM order_items WHERE source_cart_item_id = ?", Integer.class, cartItemId
                ));
                assertEquals(3, fixtures.stock(optionId));
            } else {
                assertEquals(0, cartCount);
                assertEquals(4, fixtures.stock(optionId));
            }
        } finally {
            fixtures.cleanup(memberId, productId);
        }
    }

    private static OrderCreateRequest direct(UUID requestId, Long optionId, Long addressId,
                                             int quantity, int expectedAmount) {
        return new OrderCreateRequest(requestId.toString(), OrderType.DIRECT, null,
                List.of(new OrderItemRequest(optionId, quantity)), addressId, null, expectedAmount);
    }

    private static <T> List<Attempt<T>> race(Callable<T> first, Callable<T> second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Attempt<T>> firstFuture = executor.submit(() -> runAfterGate(first, ready, start));
            Future<Attempt<T>> secondFuture = executor.submit(() -> runAfterGate(second, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS), "동시 요청 스레드가 준비되지 않았습니다.");
            start.countDown();
            return List.of(firstFuture.get(20, TimeUnit.SECONDS), secondFuture.get(20, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private static <T> Attempt<T> runAfterGate(Callable<T> task, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) return new Attempt<>(null, new IllegalStateException("start timeout"));
            return new Attempt<>(task.call(), null);
        } catch (Throwable throwable) {
            return new Attempt<>(null, throwable);
        }
    }

    private record Attempt<T>(T value, Throwable error) {
        private boolean succeeded() {
            return error == null;
        }
    }
}
