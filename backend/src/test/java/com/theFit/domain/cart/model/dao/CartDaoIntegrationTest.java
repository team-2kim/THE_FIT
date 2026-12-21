package com.theFit.domain.cart.model.dao;

import com.theFit.domain.cart.exception.CartErrorCode;
import com.theFit.domain.cart.model.dto.CartItemCreateRequest;
import com.theFit.domain.cart.model.dto.CartBatchCreateRequest;
import com.theFit.domain.cart.model.dto.CartItemUpdateRequest;
import com.theFit.domain.cart.model.dto.CartUnavailableReason;
import com.theFit.domain.cart.model.service.CartService;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class CartDaoIntegrationTest {

    @Autowired
    private CartDao cartDao;

    @Autowired
    private CartService cartService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("장바구니 목록은 상품/옵션/대표 이미지를 한 번에 조회하고 상태별 항목을 유지")
    void listMapsAvailabilityAndCurrentProductDataWithoutJoinDuplicates() {
        Long memberId = createMember();
        Long otherMemberId = createMember();
        Long productId = createProduct("셔츠", 39000, "ON_SALE");
        Long mOptionId = createOption(productId, "M", 3, true);
        Long soldOutOptionId = createOption(productId, "L", 0, true);
        Long inactiveOptionId = createOption(productId, "S", 5, false);
        Long insufficientOptionId = createOption(productId, "XL", 1, true);
        Long offSaleProductId = createProduct("판매 중단 상품", 10000, "OFF_SALE");
        Long offSaleOptionId = createOption(offSaleProductId, "FREE", 4, true);
        Long imageLessProductId = createProduct("이미지 없는 상품", 7000, "ON_SALE");
        Long imageLessOptionId = createOption(imageLessProductId, "FREE", 2, true);

        jdbcTemplate.update(
                "INSERT INTO product_images (product_id, image_url, display_order) VALUES (?, ?, 0), (?, ?, 1)",
                productId, "https://example.com/main.jpg",
                productId, "https://example.com/detail.jpg"
        );

        Long mItemId = insertCartItem(memberId, mOptionId, 2);
        Long soldOutItemId = insertCartItem(memberId, soldOutOptionId, 1);
        Long inactiveItemId = insertCartItem(memberId, inactiveOptionId, 2);
        Long insufficientItemId = insertCartItem(memberId, insufficientOptionId, 2);
        Long offSaleItemId = insertCartItem(memberId, offSaleOptionId, 1);
        Long imageLessItemId = insertCartItem(memberId, imageLessOptionId, 1);
        insertCartItem(otherMemberId, mOptionId, 1);
        jdbcTemplate.update(
                "UPDATE cart_items SET created_at = '2026-01-01 00:00:00' WHERE member_id = ?",
                memberId
        );
        jdbcTemplate.update("UPDATE products SET price = 42000 WHERE product_id = ?", productId);

        var response = cartService.getItems(memberId);

        assertEquals(6, response.itemCount());
        assertEquals(9L, response.totalQuantity());
        assertEquals(91000L, response.totalPrice());
        assertEquals(List.of(
                imageLessItemId,
                offSaleItemId,
                insufficientItemId,
                inactiveItemId,
                soldOutItemId,
                mItemId
        ), response.items().stream().map(item -> item.cartItemId()).toList());

        var mItem = response.items().stream()
                .filter(item -> item.cartItemId().equals(mItemId))
                .findFirst().orElseThrow();
        assertEquals(42000, mItem.price());
        assertEquals(3, mItem.stockQuantity());
        assertEquals(84000L, mItem.totalPrice());
        assertEquals("https://example.com/main.jpg", mItem.imageUrl());
        assertTrue(mItem.purchasable());

        assertReason(response.items(), soldOutOptionId, CartUnavailableReason.SOLD_OUT);
        assertReason(response.items(), inactiveOptionId, CartUnavailableReason.OPTION_INACTIVE);
        assertReason(response.items(), insufficientOptionId, CartUnavailableReason.INSUFFICIENT_STOCK);
        assertReason(response.items(), offSaleOptionId, CartUnavailableReason.PRODUCT_OFF_SALE);
        var imageLess = response.items().stream()
                .filter(item -> item.cartItemId().equals(imageLessItemId))
                .findFirst().orElseThrow();
        assertNull(imageLess.imageUrl());
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cart_items WHERE member_id = ? AND product_option_id = ?",
                Long.class, memberId, mOptionId
        ));
    }

    @Test
    @DisplayName("같은 옵션 수량 합산, 다른 옵션 별도 등록, 재고 미차감")
    void addCombinesOnlySameOptionAndNeverDecrementsStock() {
        Long memberId = createMember();
        Long productId = createProduct("옵션 상품", 39000, "ON_SALE");
        Long mOptionId = createOption(productId, "M", 5, true);
        Long lOptionId = createOption(productId, "L", 7, true);

        var first = cartService.addItem(memberId, new CartItemCreateRequest(mOptionId, 2));
        var combined = cartService.addItem(memberId, new CartItemCreateRequest(mOptionId, 1));
        var different = cartService.addItem(memberId, new CartItemCreateRequest(lOptionId, 1));

        assertEquals(first.cartItemId(), combined.cartItemId());
        assertEquals(3, combined.quantity());
        assertNotEquals(combined.cartItemId(), different.cartItemId());
        assertEquals(2, cartService.getItems(memberId).itemCount());
        assertEquals(5, currentStock(mOptionId));
        assertEquals(7, currentStock(lOptionId));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> cartService.addItem(memberId, new CartItemCreateRequest(mOptionId, 3))
        );
        assertEquals(CartErrorCode.INSUFFICIENT_STOCK, exception.getErrorCode());
        assertEquals(3, cartService.getItems(memberId).items().stream()
                .filter(item -> item.productOptionId().equals(mOptionId))
                .findFirst().orElseThrow().quantity());
        assertEquals(5, currentStock(mOptionId));
    }

    @Test
    @DisplayName("일괄 추가는 기존 옵션 수량을 합산하고 다른 사이즈는 별도 생성하며 재고는 유지")
    void batchAddMergesExistingAndInsertsOtherOptionsWithoutStockDeduction() {
        Long memberId = createMember();
        Long productId = createProduct("일괄 장바구니 상품", 39000, "ON_SALE");
        Long mOptionId = createOption(productId, "M", 5, true);
        Long lOptionId = createOption(productId, "L", 7, true);
        cartService.addItem(memberId, new CartItemCreateRequest(mOptionId, 1));

        var result = cartService.addItemsBatch(memberId, new CartBatchCreateRequest(List.of(
                new CartItemCreateRequest(lOptionId, 1),
                new CartItemCreateRequest(mOptionId, 1)
        )));

        assertEquals(2, result.itemCount());
        assertEquals(2L, result.requestedQuantity());
        var cart = cartService.getItems(memberId);
        assertEquals(2, cart.itemCount());
        assertEquals(2, quantity(memberId, mOptionId));
        assertEquals(1, quantity(memberId, lOptionId));
        assertEquals(5, currentStock(mOptionId));
        assertEquals(7, currentStock(lOptionId));
    }

    @Test
    @DisplayName("뒤쪽 옵션 재고 부족 시 기존 장바구니와 신규 옵션 모두 변경하지 않음")
    void batchValidatesAllRowsBeforeWritingAny() {
        Long memberId = createMember();
        Long productId = createProduct("일괄 재고 검증 상품", 39000, "ON_SALE");
        Long existingOptionId = createOption(productId, "M", 3, true);
        Long laterOptionId = createOption(productId, "L", 1, true);
        cartService.addItem(memberId, new CartItemCreateRequest(existingOptionId, 1));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                cartService.addItemsBatch(memberId, new CartBatchCreateRequest(List.of(
                        new CartItemCreateRequest(existingOptionId, 1),
                        new CartItemCreateRequest(laterOptionId, 2)
                ))));

        assertEquals(CartErrorCode.INSUFFICIENT_STOCK.getCode(), exception.getErrorCode().getCode());
        assertEquals(1, cartService.getItems(memberId).itemCount());
        assertEquals(1, quantity(memberId, existingOptionId));
        assertEquals(0, quantity(memberId, laterOptionId));
        assertEquals(3, currentStock(existingOptionId));
        assertEquals(1, currentStock(laterOptionId));
    }

    @Test
    @DisplayName("수량 변경은 최종 수량 기준이며 회원 소유권과 삭제 범위를 제한")
    void updatesAndDeletesOnlyCurrentMembersCartItems() {
        Long memberId = createMember();
        Long otherMemberId = createMember();
        Long productId = createProduct("수량 변경 상품", 15000, "ON_SALE");
        Long optionId = createOption(productId, "M", 3, true);
        var item = cartService.addItem(memberId, new CartItemCreateRequest(optionId, 1));
        var otherItem = cartService.addItem(otherMemberId, new CartItemCreateRequest(optionId, 1));

        var updated = cartService.updateQuantity(
                memberId, item.cartItemId(), new CartItemUpdateRequest(3)
        );
        assertEquals(3, updated.quantity());
        assertEquals(3, currentStock(optionId));
        assertDoesNotThrow(() -> cartService.updateQuantity(
                memberId, item.cartItemId(), new CartItemUpdateRequest(3)
        ));

        BusinessException insufficient = assertThrows(
                BusinessException.class,
                () -> cartService.updateQuantity(
                        memberId, item.cartItemId(), new CartItemUpdateRequest(4)
                )
        );
        assertEquals(CartErrorCode.INSUFFICIENT_STOCK, insufficient.getErrorCode());

        BusinessException otherMember = assertThrows(
                BusinessException.class,
                () -> cartService.deleteItem(memberId, otherItem.cartItemId())
        );
        assertEquals(CartErrorCode.CART_ITEM_NOT_FOUND, otherMember.getErrorCode());

        jdbcTemplate.update("UPDATE product_options SET is_active = FALSE WHERE product_option_id = ?", optionId);
        assertDoesNotThrow(() -> cartService.deleteItem(memberId, item.cartItemId()));
        cartService.deleteAllItems(memberId);
        assertEquals(1, cartService.getItems(otherMemberId).itemCount());
        cartService.deleteAllItems(memberId);
        assertEquals(1, cartService.getItems(otherMemberId).itemCount());
    }

    @Test
    @DisplayName("존재하지 않거나 다른 회원 소유 장바구니 항목은 같은 404 처리")
    void missingAndForeignCartItemsAreIndistinguishable() {
        Long memberId = createMember();
        Long otherMemberId = createMember();
        Long productId = createProduct("소유권 상품", 15000, "ON_SALE");
        Long optionId = createOption(productId, "FREE", 2, true);
        var otherItem = cartService.addItem(otherMemberId, new CartItemCreateRequest(optionId, 1));

        BusinessException foreignException = assertThrows(
                BusinessException.class,
                () -> cartService.updateQuantity(
                        memberId, otherItem.cartItemId(), new CartItemUpdateRequest(1)
                )
        );
        BusinessException missingException = assertThrows(
                BusinessException.class,
                () -> cartService.updateQuantity(
                        memberId, Long.MAX_VALUE, new CartItemUpdateRequest(1)
                )
        );

        assertEquals(CartErrorCode.CART_ITEM_NOT_FOUND, foreignException.getErrorCode());
        assertEquals(foreignException.getErrorCode(), missingException.getErrorCode());
        assertEquals(1, cartService.getItems(otherMemberId).itemCount());
    }

    private void assertReason(
            List<com.theFit.domain.cart.model.dto.CartItemResponse> items,
            Long optionId,
            CartUnavailableReason reason
    ) {
        var response = items.stream()
                .filter(item -> item.productOptionId().equals(optionId))
                .findFirst().orElseThrow();
        assertFalse(response.purchasable());
        assertEquals(reason, response.unavailableReason());
    }

    private int currentStock(Long productOptionId) {
        return jdbcTemplate.queryForObject(
                "SELECT stock_quantity FROM product_options WHERE product_option_id = ?",
                Integer.class, productOptionId
        );
    }

    private int quantity(Long memberId, Long productOptionId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cart_items WHERE member_id = ? AND product_option_id = ?",
                Integer.class, memberId, productOptionId
        );
        if (count == null || count == 0) return 0;
        Integer quantity = jdbcTemplate.queryForObject(
                "SELECT quantity FROM cart_items WHERE member_id = ? AND product_option_id = ?",
                Integer.class, memberId, productOptionId
        );
        return quantity == null ? 0 : quantity;
    }

    private Long createMember() {
        jdbcTemplate.update(
                "INSERT INTO members (email, password, nickname) VALUES (?, 'test-hash', '장바구니테스트')",
                UUID.randomUUID() + "@example.com"
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long createProduct(String name, int price, String status) {
        jdbcTemplate.update(
                "INSERT INTO products (category_id, style_id, product_name, price, stock_quantity, status) " +
                        "SELECT category.category_id, style.style_id, ?, ?, 999, ? " +
                        "FROM categories category JOIN styles style ON style.style_code = 'BASIC_MINIMAL' " +
                        "WHERE category.category_code = 'T_SHIRT'",
                name + " " + UUID.randomUUID(), price, status
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long createOption(Long productId, String size, int stock, boolean active) {
        jdbcTemplate.update(
                "INSERT INTO product_options (product_id, color, size, stock_quantity, is_active) " +
                        "VALUES (?, 'DEFAULT', ?, ?, ?)",
                productId, size, stock, active
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long insertCartItem(Long memberId, Long productOptionId, int quantity) {
        jdbcTemplate.update(
                "INSERT INTO cart_items (member_id, product_option_id, quantity) VALUES (?, ?, ?)",
                memberId, productOptionId, quantity
        );
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
