package com.theFit.domain.cart.model.service;

import com.theFit.domain.cart.exception.CartErrorCode;
import com.theFit.domain.cart.model.dto.CartBatchCreateRequest;
import com.theFit.domain.cart.model.dto.CartItemCreateRequest;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CartBatchConcurrencyIntegrationTest {

    @Autowired
    private CartService cartService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("옵션 입력 순서가 반대인 동시 배치는 정렬 잠금으로 모두 완료되고 수량을 합산")
    void reverseOptionOrdersUseStableLockOrder() throws Exception {
        Long memberId = createMember();
        Long productId = createProduct();
        Long mOptionId = createOption(productId, "M", 10);
        Long lOptionId = createOption(productId, "L", 10);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<String> first = executor.submit(() -> batchWhenReleased(start, memberId, List.of(
                    new CartItemCreateRequest(mOptionId, 1),
                    new CartItemCreateRequest(lOptionId, 1)
            )));
            Future<String> second = executor.submit(() -> batchWhenReleased(start, memberId, List.of(
                    new CartItemCreateRequest(lOptionId, 1),
                    new CartItemCreateRequest(mOptionId, 1)
            )));
            start.countDown();

            assertEquals("SUCCESS", first.get(15, TimeUnit.SECONDS));
            assertEquals("SUCCESS", second.get(15, TimeUnit.SECONDS));
            assertEquals(2, quantity(memberId, mOptionId));
            assertEquals(2, quantity(memberId, lOptionId));
            assertEquals(1, optionCartRowCount(memberId, mOptionId));
            assertEquals(1, optionCartRowCount(memberId, lOptionId));
        } finally {
            executor.shutdownNow();
            cleanup(memberId, productId);
        }
    }

    @Test
    @DisplayName("동일 회원의 단일 추가와 배치 추가는 기존 수량 합산 후 재고 초과를 거절")
    void concurrentSingleAndBatchDoNotExceedStock() throws Exception {
        Long memberId = createMember();
        Long productId = createProduct();
        Long mOptionId = createOption(productId, "M", 5);
        Long lOptionId = createOption(productId, "L", 3);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<String> batch = executor.submit(() -> batchWhenReleased(start, memberId, List.of(
                    new CartItemCreateRequest(mOptionId, 1),
                    new CartItemCreateRequest(lOptionId, 2)
            )));
            Future<String> single = executor.submit(() -> {
                start.await();
                try {
                    cartService.addItem(memberId, new CartItemCreateRequest(lOptionId, 2));
                    return "SUCCESS";
                } catch (BusinessException exception) {
                    return exception.getErrorCode().getCode();
                }
            });
            start.countDown();

            List<String> results = List.of(batch.get(15, TimeUnit.SECONDS), single.get(15, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter("SUCCESS"::equals).count());
            assertEquals(1, results.stream()
                    .filter(CartErrorCode.INSUFFICIENT_STOCK.getCode()::equals).count());
            assertEquals(2, quantity(memberId, lOptionId));
            assertEquals("SUCCESS".equals(results.get(0)) ? 1 : 0, quantity(memberId, mOptionId));
            assertEquals(3, stock(lOptionId));
        } finally {
            executor.shutdownNow();
            cleanup(memberId, productId);
        }
    }

    @Test
    @DisplayName("서로 다른 회원의 동일 옵션 장바구니는 독립적으로 유지되고 실제 재고는 미차감")
    void differentMembersKeepSeparateCartRowsWithoutStockDeduction() throws Exception {
        Long firstMemberId = createMember();
        Long secondMemberId = createMember();
        Long productId = createProduct();
        Long optionId = createOption(productId, "250", 3);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<String> first = executor.submit(() -> batchWhenReleased(start, firstMemberId, List.of(
                    new CartItemCreateRequest(optionId, 2)
            )));
            Future<String> second = executor.submit(() -> batchWhenReleased(start, secondMemberId, List.of(
                    new CartItemCreateRequest(optionId, 2)
            )));
            start.countDown();

            List<String> results = List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
            assertEquals(2, results.stream().filter("SUCCESS"::equals).count());
            assertEquals(0, results.stream()
                    .filter(CartErrorCode.INSUFFICIENT_STOCK.getCode()::equals).count());
            assertEquals(2, quantity(firstMemberId, optionId));
            assertEquals(2, quantity(secondMemberId, optionId));
            assertEquals(2, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM cart_items WHERE product_option_id = ?", Integer.class, optionId
            ));
            assertEquals(2, jdbcTemplate.queryForObject(
                    "SELECT COUNT(DISTINCT member_id) FROM cart_items WHERE product_option_id = ?", Integer.class, optionId
            ));
            assertEquals(3, stock(optionId));
        } finally {
            executor.shutdownNow();
            jdbcTemplate.update("DELETE FROM cart_items WHERE member_id IN (?, ?)", firstMemberId, secondMemberId);
            jdbcTemplate.update("DELETE FROM product_options WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM products WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM members WHERE member_id IN (?, ?)", firstMemberId, secondMemberId);
        }
    }

    private String batchWhenReleased(
            CountDownLatch start,
            Long memberId,
            List<CartItemCreateRequest> items
    ) throws InterruptedException {
        start.await();
        try {
            cartService.addItemsBatch(memberId, new CartBatchCreateRequest(items));
            return "SUCCESS";
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    private Long createMember() {
        jdbcTemplate.update(
                "INSERT INTO members (email, password, nickname) VALUES (?, 'test-hash', '배치동시성테스트')",
                UUID.randomUUID() + "@example.com"
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long createProduct() {
        jdbcTemplate.update(
                "INSERT INTO products (category_id, style_id, product_name, price, stock_quantity, status) " +
                        "SELECT category.category_id, style.style_id, ?, 39000, 999, 'ON_SALE' " +
                        "FROM categories category JOIN styles style ON style.style_code = 'BASIC_MINIMAL' " +
                        "WHERE category.category_code = 'T_SHIRT'",
                "장바구니 배치 동시성 테스트 " + UUID.randomUUID()
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long createOption(Long productId, String size, int stock) {
        jdbcTemplate.update(
                "INSERT INTO product_options (product_id, color, size, stock_quantity, is_active) " +
                        "VALUES (?, 'DEFAULT', ?, ?, TRUE)",
                productId, size, stock
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private int quantity(Long memberId, Long optionId) {
        Integer count = optionCartRowCount(memberId, optionId);
        if (count == 0) return 0;
        return jdbcTemplate.queryForObject(
                "SELECT quantity FROM cart_items WHERE member_id = ? AND product_option_id = ?",
                Integer.class, memberId, optionId
        );
    }

    private int optionCartRowCount(Long memberId, Long optionId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cart_items WHERE member_id = ? AND product_option_id = ?",
                Integer.class, memberId, optionId
        );
    }

    private int stock(Long optionId) {
        return jdbcTemplate.queryForObject(
                "SELECT stock_quantity FROM product_options WHERE product_option_id = ?",
                Integer.class, optionId
        );
    }

    private void cleanup(Long memberId, Long productId) {
        jdbcTemplate.update("DELETE FROM cart_items WHERE member_id = ?", memberId);
        jdbcTemplate.update("DELETE FROM product_options WHERE product_id = ?", productId);
        jdbcTemplate.update("DELETE FROM products WHERE product_id = ?", productId);
        jdbcTemplate.update("DELETE FROM members WHERE member_id = ?", memberId);
    }
}
