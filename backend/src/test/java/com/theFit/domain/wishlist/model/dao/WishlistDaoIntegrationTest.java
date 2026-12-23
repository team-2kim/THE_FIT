package com.theFit.domain.wishlist.model.dao;

import com.theFit.domain.wishlist.model.service.WishlistService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Transactional
class WishlistDaoIntegrationTest {
    @Autowired
    private WishlistService wishlistService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("찜 전체 해제는 MySQL에서 본인 행만 삭제하고 반복 및 빈 목록 요청을 허용")
    void deletesOnlyTheAuthenticatedMembersWishlistAndIsIdempotent() {
        Long owner = createMember();
        Long otherMember = createMember();
        Long emptyMember = createMember();
        Long productId = createProduct();
        jdbc.update("INSERT INTO wishlists (member_id, product_id) VALUES (?, ?)", owner, productId);
        jdbc.update("INSERT INTO wishlists (member_id, product_id) VALUES (?, ?)", otherMember, productId);
        Long optionId = jdbc.queryForObject(
                "SELECT product_option_id FROM product_options WHERE product_id = ?", Long.class, productId);
        jdbc.update("INSERT INTO cart_items (member_id, product_option_id, quantity) VALUES (?, ?, 2)",
                owner, optionId);
        Long imageId = createMemberImage(owner);
        Long fittingId = createSavedFitting(owner, imageId, productId);

        wishlistService.removeAllWishlists(owner);
        wishlistService.removeAllWishlists(owner);
        wishlistService.removeAllWishlists(emptyMember);

        assertEquals(0, wishlistCount(owner));
        assertEquals(1, wishlistCount(otherMember));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM cart_items WHERE member_id = ? AND product_option_id = ? AND quantity = 2",
                Integer.class, owner, optionId));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM virtual_fittings WHERE fitting_id = ? AND member_id = ? AND is_saved = TRUE",
                Integer.class, fittingId, owner));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM virtual_fitting_products WHERE fitting_id = ? AND product_id = ?",
                Integer.class, fittingId, productId));
    }

    private Long createMember() {
        jdbc.update("INSERT INTO members (email, password, nickname) VALUES (?, 'test-hash', '찜통합테스트')",
                UUID.randomUUID() + "@example.com");
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long createProduct() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        jdbc.update("INSERT INTO categories (category_name, category_code) VALUES (?, ?)",
                "찜 테스트 카테고리", "WISH_" + suffix);
        Long categoryId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO styles (style_name, style_code) VALUES (?, ?)",
                "찜 테스트 스타일 " + suffix, "WISH_STYLE_" + suffix);
        Long styleId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO products (category_id, style_id, product_name, price, stock_quantity, status) " +
                        "VALUES (?, ?, ?, 10000, 5, 'ON_SALE')",
                categoryId, styleId, "찜 테스트 상품 " + suffix);
        Long productId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO product_options (product_id, color, size, stock_quantity, is_active, display_order) " +
                        "VALUES (?, 'DEFAULT', 'FREE', 5, TRUE, 0)", productId);
        return productId;
    }

    private Long createMemberImage(Long memberId) {
        jdbc.update("INSERT INTO member_images (member_id, image_key, original_filename, content_type, file_size, is_active) " +
                        "VALUES (?, 'test/wishlist-owner.jpg', 'owner.jpg', 'image/jpeg', 10, TRUE)", memberId);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long createSavedFitting(Long memberId, Long imageId, Long productId) {
        jdbc.update("INSERT INTO virtual_fittings (member_id, image_id, request_id, fitting_status, result_image_key, " +
                        "is_saved, saved_at, completed_at) VALUES (?, ?, ?, 'COMPLETED', 'test/fitting.jpg', TRUE, " +
                        "CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", memberId, imageId, UUID.randomUUID().toString());
        Long fittingId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO virtual_fitting_products (fitting_id, product_id, garment_category, display_order) " +
                        "VALUES (?, ?, 'TOP', 0)", fittingId, productId);
        return fittingId;
    }

    private int wishlistCount(Long memberId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM wishlists WHERE member_id = ?", Integer.class, memberId);
    }
}
