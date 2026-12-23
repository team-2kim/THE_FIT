package com.theFit.domain.order;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

public final class OrderTestFixtures {

    private final JdbcTemplate jdbcTemplate;

    public OrderTestFixtures(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Long createMember() {
        jdbcTemplate.update(
                "INSERT INTO members (email, password, nickname) VALUES (?, 'test-hash', '주문테스트')",
                UUID.randomUUID() + "@example.com"
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public Long createProduct(int price) {
        jdbcTemplate.update(
                "INSERT INTO products (category_id, style_id, product_name, price, stock_quantity, status) " +
                        "SELECT category.category_id, style.style_id, ?, ?, 999, 'ON_SALE' " +
                        "FROM categories category JOIN styles style ON style.style_code = 'BASIC_MINIMAL' " +
                        "WHERE category.category_code = 'T_SHIRT'",
                "주문 통합 테스트 " + UUID.randomUUID(), price
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public Long createOption(Long productId, String size, int stock, boolean active) {
        jdbcTemplate.update(
                "INSERT INTO product_options (product_id, color, size, stock_quantity, is_active) " +
                        "VALUES (?, 'DEFAULT', ?, ?, ?)",
                productId, size, stock, active
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public Long createAddress(Long memberId) {
        jdbcTemplate.update(
                "INSERT INTO addresses " +
                        "(member_id, address_name, recipient_name, recipient_phone, postal_code, address, address_detail, is_default) " +
                        "VALUES (?, '집', '홍길동', '01012345678', '01234', '서울특별시 테스트 주소', '101호', TRUE)",
                memberId
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public Long createCartItem(Long memberId, Long optionId, int quantity) {
        jdbcTemplate.update(
                "INSERT INTO cart_items (member_id, product_option_id, quantity) VALUES (?, ?, ?)",
                memberId, optionId, quantity
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public void addPrimaryImage(Long productId, String imageKey) {
        jdbcTemplate.update(
                "INSERT INTO product_images (product_id, image_url, display_order) VALUES (?, ?, 0)",
                productId, imageKey
        );
    }

    public int stock(Long optionId) {
        return jdbcTemplate.queryForObject(
                "SELECT stock_quantity FROM product_options WHERE product_option_id = ?",
                Integer.class, optionId
        );
    }

    public int orderCount(Long memberId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM orders WHERE member_id = ?", Integer.class, memberId
        );
    }

    public void cleanup(Long memberId, Long productId) {
        jdbcTemplate.update(
                "DELETE oc FROM order_cancellations oc JOIN orders o ON o.order_id = oc.order_id " +
                        "WHERE o.member_id = ?", memberId
        );
        jdbcTemplate.update("DELETE d FROM deliveries d JOIN orders o ON o.order_id = d.order_id WHERE o.member_id = ?", memberId);
        jdbcTemplate.update(
                "DELETE pay FROM payments pay JOIN orders o ON o.order_id = pay.order_id WHERE o.member_id = ?",
                memberId
        );
        jdbcTemplate.update(
                "DELETE oi FROM order_items oi JOIN orders o ON o.order_id = oi.order_id WHERE o.member_id = ?",
                memberId
        );
        jdbcTemplate.update("DELETE FROM orders WHERE member_id = ?", memberId);
        jdbcTemplate.update("DELETE FROM cart_items WHERE member_id = ?", memberId);
        jdbcTemplate.update("DELETE FROM addresses WHERE member_id = ?", memberId);
        jdbcTemplate.update("DELETE FROM product_images WHERE product_id = ?", productId);
        jdbcTemplate.update("DELETE FROM product_options WHERE product_id = ?", productId);
        jdbcTemplate.update("DELETE FROM products WHERE product_id = ?", productId);
        jdbcTemplate.update("DELETE FROM members WHERE member_id = ?", memberId);
    }

    public void cleanupMembers(Long firstMemberId, Long secondMemberId, Long productId) {
        jdbcTemplate.update(
                "DELETE oc FROM order_cancellations oc JOIN orders o ON o.order_id = oc.order_id " +
                        "WHERE o.member_id IN (?, ?)", firstMemberId, secondMemberId
        );
        jdbcTemplate.update(
                "DELETE d FROM deliveries d JOIN orders o ON o.order_id = d.order_id WHERE o.member_id IN (?, ?)",
                firstMemberId, secondMemberId
        );
        jdbcTemplate.update(
                "DELETE pay FROM payments pay JOIN orders o ON o.order_id = pay.order_id " +
                        "WHERE o.member_id IN (?, ?)",
                firstMemberId, secondMemberId
        );
        jdbcTemplate.update(
                "DELETE oi FROM order_items oi JOIN orders o ON o.order_id = oi.order_id " +
                        "WHERE o.member_id IN (?, ?)",
                firstMemberId, secondMemberId
        );
        jdbcTemplate.update("DELETE FROM orders WHERE member_id IN (?, ?)", firstMemberId, secondMemberId);
        jdbcTemplate.update("DELETE FROM cart_items WHERE member_id IN (?, ?)", firstMemberId, secondMemberId);
        jdbcTemplate.update("DELETE FROM addresses WHERE member_id IN (?, ?)", firstMemberId, secondMemberId);
        jdbcTemplate.update("DELETE FROM product_images WHERE product_id = ?", productId);
        jdbcTemplate.update("DELETE FROM product_options WHERE product_id = ?", productId);
        jdbcTemplate.update("DELETE FROM products WHERE product_id = ?", productId);
        jdbcTemplate.update("DELETE FROM members WHERE member_id IN (?, ?)", firstMemberId, secondMemberId);
    }
}
