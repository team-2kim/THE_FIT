package com.theFit.domain.cart.model.service;

import com.theFit.domain.cart.exception.CartErrorCode;
import com.theFit.domain.cart.model.dto.CartItemCreateRequest;
import com.theFit.domain.cart.model.service.CartService;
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
class CartConcurrencyIntegrationTest {

    @Autowired
    private CartService cartService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("동일 옵션의 동시 추가는 수량 유실, 중복 행 및 재고 초과를 막음")
    void concurrentAddsSerializeAgainstOptionStock() throws Exception {
        Long memberId = createMember();
        Long productId = createProduct();
        Long optionId = createOption(productId, 3);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<String> first = executor.submit(() -> addWhenReleased(start, memberId, optionId));
            Future<String> second = executor.submit(() -> addWhenReleased(start, memberId, optionId));
            start.countDown();

            List<String> outcomes = List.of(
                    first.get(10, TimeUnit.SECONDS),
                    second.get(10, TimeUnit.SECONDS)
            );

            assertEquals(1, outcomes.stream().filter("SUCCESS"::equals).count());
            assertEquals(1, outcomes.stream()
                    .filter(CartErrorCode.INSUFFICIENT_STOCK.name()::equals)
                    .count());
            assertEquals(1, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM cart_items WHERE member_id = ? AND product_option_id = ?",
                    Integer.class, memberId, optionId
            ));
            assertEquals(2, jdbcTemplate.queryForObject(
                    "SELECT quantity FROM cart_items WHERE member_id = ? AND product_option_id = ?",
                    Integer.class, memberId, optionId
            ));
            assertEquals(3, jdbcTemplate.queryForObject(
                    "SELECT stock_quantity FROM product_options WHERE product_option_id = ?",
                    Integer.class, optionId
            ));
        } finally {
            executor.shutdownNow();
            jdbcTemplate.update("DELETE FROM cart_items WHERE member_id = ?", memberId);
            jdbcTemplate.update("DELETE FROM product_options WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM products WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM members WHERE member_id = ?", memberId);
        }
    }

    private String addWhenReleased(CountDownLatch start, Long memberId, Long productOptionId)
            throws InterruptedException {
        start.await();
        try {
            cartService.addItem(memberId, new CartItemCreateRequest(productOptionId, 2));
            return "SUCCESS";
        } catch (BusinessException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    private Long createMember() {
        jdbcTemplate.update(
                "INSERT INTO members (email, password, nickname) VALUES (?, 'test-hash', '동시성테스트')",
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
                "장바구니 동시성 테스트 " + UUID.randomUUID()
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long createOption(Long productId, int stockQuantity) {
        jdbcTemplate.update(
                "INSERT INTO product_options (product_id, color, size, stock_quantity, is_active) " +
                        "VALUES (?, 'DEFAULT', 'M', ?, TRUE)",
                productId, stockQuantity
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
