package com.theFit.domain.cart.model.service;

import com.theFit.domain.cart.model.dto.CartBatchCreateRequest;
import com.theFit.domain.cart.model.dto.CartItemCreateRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CartBatchAtomicityIntegrationTest {

    @Autowired
    private CartService cartService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("기존 수량 UPDATE 후 INSERT가 DB 오류를 내면 일괄 변경 전체를 롤백")
    void rollsBackExistingUpdateWhenFollowingInsertFails() {
        Long memberId = createMember();
        Long productId = createProduct();
        Long firstOptionId = createOption(productId, "M", 5);
        Long secondOptionId = createOption(productId, "L", 5);
        cartService.addItem(memberId, new CartItemCreateRequest(firstOptionId, 1));

        String triggerName = "fail_batch_insert_" + UUID.randomUUID().toString().replace("-", "");
        try {
            jdbcTemplate.execute("CREATE TRIGGER " + triggerName + " BEFORE INSERT ON cart_items " +
                    "FOR EACH ROW BEGIN SIGNAL SQLSTATE '45000' " +
                    "SET MESSAGE_TEXT = 'forced batch insert failure'; END");

            assertThrows(RuntimeException.class, () -> cartService.addItemsBatch(
                    memberId,
                    new CartBatchCreateRequest(List.of(
                            new CartItemCreateRequest(secondOptionId, 1),
                            new CartItemCreateRequest(firstOptionId, 1)
                    ))
            ));

            assertEquals(1, quantity(memberId, firstOptionId));
            assertEquals(0, quantity(memberId, secondOptionId));
            assertEquals(5, stock(firstOptionId));
            assertEquals(5, stock(secondOptionId));
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS " + triggerName);
            jdbcTemplate.update("DELETE FROM cart_items WHERE member_id = ?", memberId);
            jdbcTemplate.update("DELETE FROM product_options WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM products WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM members WHERE member_id = ?", memberId);
        }
    }

    private Long createMember() {
        jdbcTemplate.update(
                "INSERT INTO members (email, password, nickname) VALUES (?, 'test-hash', '배치원자성테스트')",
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
                "장바구니 원자성 테스트 " + UUID.randomUUID()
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
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cart_items WHERE member_id = ? AND product_option_id = ?",
                Integer.class, memberId, optionId
        );
        return count == null || count == 0 ? 0 : jdbcTemplate.queryForObject(
                "SELECT quantity FROM cart_items WHERE member_id = ? AND product_option_id = ?",
                Integer.class, memberId, optionId
        );
    }

    private int stock(Long optionId) {
        return jdbcTemplate.queryForObject(
                "SELECT stock_quantity FROM product_options WHERE product_option_id = ?",
                Integer.class, optionId
        );
    }
}
