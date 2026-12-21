package com.theFit.domain.cart.model.service;

import com.theFit.domain.cart.exception.CartErrorCode;
import com.theFit.domain.cart.model.dao.CartDao;
import com.theFit.domain.cart.model.dto.CartItem;
import com.theFit.domain.cart.model.dto.CartItemCreateRequest;
import com.theFit.domain.cart.model.dto.CartItemUpdateRequest;
import com.theFit.domain.cart.model.dto.CartProductOption;
import com.theFit.domain.cart.model.dto.CartUnavailableReason;
import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CartServiceImplTest {

    private CartDao cartDao;
    private ProductImageService productImageService;
    private CartServiceImpl service;

    @BeforeEach
    void setUp() {
        cartDao = mock(CartDao.class);
        productImageService = mock(ProductImageService.class);
        service = new CartServiceImpl(cartDao, productImageService);
        when(productImageService.resolveImageUrl(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("같은 옵션을 추가하면 기존 수량에 더하고 옵션 재고는 변경하지 않음")
    void addItemIncrementsExistingQuantity() {
        when(cartDao.findProductOptionForUpdate(256L)).thenReturn(option(256L, 3, true, "ON_SALE"));
        when(cartDao.findProductForUpdate(1256L)).thenReturn(product(1256L, "ON_SALE"));
        when(cartDao.findByMemberAndProductOptionForUpdate(7L, 256L))
                .thenReturn(item(20L, 7L, 256L, 2, 3, true, "ON_SALE", 39000));
        when(cartDao.updateQuantity(7L, 20L, 3)).thenReturn(1);
        when(cartDao.findByMemberAndCartItemId(7L, 20L))
                .thenReturn(item(20L, 7L, 256L, 3, 3, true, "ON_SALE", 39000));

        var response = service.addItem(7L, new CartItemCreateRequest(256L, 1));

        assertEquals(20L, response.cartItemId());
        assertEquals(3, response.quantity());
        assertEquals(117000L, response.totalPrice());
        assertTrue(response.purchasable());
        verify(cartDao).updateQuantity(7L, 20L, 3);
        verify(cartDao, never()).insert(any());
    }

    @Test
    @DisplayName("새 옵션은 장바구니 항목을 생성")
    void addItemCreatesNewLine() {
        when(cartDao.findProductOptionForUpdate(257L)).thenReturn(option(257L, 5, true, "ON_SALE"));
        when(cartDao.findProductForUpdate(1257L)).thenReturn(product(1257L, "ON_SALE"));
        when(cartDao.findByMemberAndProductOptionForUpdate(7L, 257L)).thenReturn(null);
        when(cartDao.insert(any())).thenAnswer(invocation -> {
            CartItem item = invocation.getArgument(0);
            item.setCartItemId(21L);
            return 1;
        });
        when(cartDao.findByMemberAndCartItemId(7L, 21L))
                .thenReturn(item(21L, 7L, 257L, 1, 5, true, "ON_SALE", 39000));

        var response = service.addItem(7L, new CartItemCreateRequest(257L, 1));

        assertEquals(21L, response.cartItemId());
        assertEquals(257L, response.productOptionId());
        verify(cartDao).insert(any(CartItem.class));
        verify(cartDao, never()).updateQuantity(anyLong(), anyLong(), anyInt());
    }

    @Test
    @DisplayName("기존 수량과 추가 수량 합계가 재고를 넘으면 변경하지 않음")
    void addItemRejectsCombinedQuantityOverStock() {
        when(cartDao.findProductOptionForUpdate(256L)).thenReturn(option(256L, 3, true, "ON_SALE"));
        when(cartDao.findProductForUpdate(1256L)).thenReturn(product(1256L, "ON_SALE"));
        when(cartDao.findByMemberAndProductOptionForUpdate(7L, 256L))
                .thenReturn(item(20L, 7L, 256L, 2, 3, true, "ON_SALE", 39000));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.addItem(7L, new CartItemCreateRequest(256L, 2))
        );

        assertEquals(CartErrorCode.INSUFFICIENT_STOCK, exception.getErrorCode());
        verify(cartDao, never()).insert(any());
        verify(cartDao, never()).updateQuantity(anyLong(), anyLong(), anyInt());
    }

    @Test
    @DisplayName("옵션 존재, 판매 상태, 활성 상태 및 품절을 검증")
    void addItemValidatesOptionAndProductState() {
        when(cartDao.findProductOptionForUpdate(900L)).thenReturn(null);
        when(cartDao.findProductOptionForUpdate(901L)).thenReturn(option(901L, 3, true, "OFF_SALE"));
        when(cartDao.findProductOptionForUpdate(902L)).thenReturn(option(902L, 3, false, "ON_SALE"));
        when(cartDao.findProductOptionForUpdate(903L)).thenReturn(option(903L, 0, true, "ON_SALE"));
        when(cartDao.findProductForUpdate(1901L)).thenReturn(product(1901L, "OFF_SALE"));
        when(cartDao.findProductForUpdate(1902L)).thenReturn(product(1902L, "ON_SALE"));
        when(cartDao.findProductForUpdate(1903L)).thenReturn(product(1903L, "ON_SALE"));

        assertAddError(900L, CartErrorCode.PRODUCT_OPTION_NOT_FOUND);
        assertAddError(901L, CartErrorCode.PRODUCT_NOT_ON_SALE);
        assertAddError(902L, CartErrorCode.PRODUCT_OPTION_INACTIVE);
        assertAddError(903L, CartErrorCode.PRODUCT_OUT_OF_STOCK);
        verify(cartDao, never()).insert(any());
    }

    @Test
    @DisplayName("목록은 구매 불가 항목도 유지하고 구매 가능 항목만 금액 합계에 포함")
    void listIncludesUnavailableItemsAndTotalsOnlyPurchasableItems() {
        when(cartDao.findByMemberId(7L)).thenReturn(List.of(
                item(1L, 7L, 101L, 2, 3, true, "ON_SALE", 39000),
                item(2L, 7L, 102L, 1, 0, true, "ON_SALE", 10000),
                item(3L, 7L, 103L, 2, 10, false, "ON_SALE", 20000),
                item(4L, 7L, 104L, 1, 10, true, "OFF_SALE", 5000),
                item(5L, 7L, 105L, 3, 1, true, "ON_SALE", 7000)
        ));

        var response = service.getItems(7L);

        assertEquals(5, response.itemCount());
        assertEquals(9L, response.totalQuantity());
        assertEquals(78000L, response.totalPrice());
        assertEquals(Arrays.asList(
                null,
                CartUnavailableReason.SOLD_OUT,
                CartUnavailableReason.OPTION_INACTIVE,
                CartUnavailableReason.PRODUCT_OFF_SALE,
                CartUnavailableReason.INSUFFICIENT_STOCK
        ), response.items().stream().map(item -> item.unavailableReason()).toList());
        assertEquals(78000L, response.items().get(0).totalPrice());
        verify(cartDao).findByMemberId(7L);
        verify(productImageService, times(5)).resolveImageUrl(any());
    }

    @Test
    @DisplayName("빈 장바구니 합계는 모두 0")
    void emptyCartReturnsZeroTotals() {
        when(cartDao.findByMemberId(7L)).thenReturn(List.of());

        var response = service.getItems(7L);

        assertTrue(response.items().isEmpty());
        assertEquals(0, response.itemCount());
        assertEquals(0L, response.totalQuantity());
        assertEquals(0L, response.totalPrice());
        verifyNoInteractions(productImageService);
    }

    @Test
    @DisplayName("대표 이미지 URL 생성 실패는 null 이미지로 반환하고 장바구니 조회 유지")
    void imageUrlFailureDoesNotFailCartList() {
        CartItem item = item(1L, 7L, 101L, 1, 2, true, "ON_SALE", 10000);
        item.setImageKey("musinsa/unavailable.jpg");
        when(cartDao.findByMemberId(7L)).thenReturn(List.of(item));
        when(productImageService.resolveImageUrl("musinsa/unavailable.jpg")).thenReturn(null);

        var response = service.getItems(7L);

        assertEquals(1, response.itemCount());
        assertNull(response.items().getFirst().imageUrl());
        assertTrue(response.items().getFirst().purchasable());
    }

    @Test
    @DisplayName("전체 금액 합계의 Long 오버플로를 방지")
    void totalPriceOverflowReturnsBusinessError() {
        when(cartDao.findByMemberId(7L)).thenReturn(List.of(
                item(1L, 7L, 101L, Integer.MAX_VALUE, Integer.MAX_VALUE, true, "ON_SALE", Integer.MAX_VALUE),
                item(2L, 7L, 102L, Integer.MAX_VALUE, Integer.MAX_VALUE, true, "ON_SALE", Integer.MAX_VALUE),
                item(3L, 7L, 103L, Integer.MAX_VALUE, Integer.MAX_VALUE, true, "ON_SALE", Integer.MAX_VALUE)
        ));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.getItems(7L)
        );

        assertEquals(CartErrorCode.CART_TOTAL_OVERFLOW, exception.getErrorCode());
    }

    @Test
    @DisplayName("동일 수량 변경도 성공하며 DB에 불필요한 UPDATE를 보내지 않음")
    void updateSameQuantityIsSuccessful() {
        when(cartDao.findProductOptionIdByMemberAndCartItemId(7L, 20L)).thenReturn(256L);
        when(cartDao.findProductOptionForUpdate(256L)).thenReturn(option(256L, 3, true, "ON_SALE"));
        when(cartDao.findProductForUpdate(1256L)).thenReturn(product(1256L, "ON_SALE"));
        when(cartDao.findForUpdateByMemberAndCartItemId(7L, 20L))
                .thenReturn(item(20L, 7L, 256L, 2, 3, true, "ON_SALE", 39000));
        when(cartDao.findByMemberAndCartItemId(7L, 20L))
                .thenReturn(item(20L, 7L, 256L, 2, 3, true, "ON_SALE", 39000));

        var response = service.updateQuantity(7L, 20L, new CartItemUpdateRequest(2));

        assertEquals(2, response.quantity());
        verify(cartDao, never()).updateQuantity(anyLong(), anyLong(), anyInt());
    }

    @Test
    @DisplayName("삭제는 회원 ID와 항목 ID를 함께 전달")
    void deleteIsScopedToMember() {
        when(cartDao.deleteByMemberAndCartItemId(7L, 20L)).thenReturn(1);

        assertDoesNotThrow(() -> service.deleteItem(7L, 20L));

        verify(cartDao).deleteByMemberAndCartItemId(7L, 20L);
    }

    private void assertAddError(Long productOptionId, CartErrorCode expected) {
        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.addItem(7L, new CartItemCreateRequest(productOptionId, 1))
        );
        assertEquals(expected, exception.getErrorCode());
    }

    private static CartProductOption option(
            Long id,
            int stock,
            boolean active,
            String productStatus
    ) {
        CartProductOption option = new CartProductOption();
        option.setProductOptionId(id);
        option.setProductId(id + 1000);
        option.setStockQuantity(stock);
        option.setActive(active);
        option.setProductStatus(productStatus);
        return option;
    }

    private static CartProductOption product(Long id, String status) {
        CartProductOption product = new CartProductOption();
        product.setProductId(id);
        product.setProductName("테스트 상품 " + id);
        product.setProductStatus(status);
        return product;
    }

    private static CartItem item(
            Long id,
            Long memberId,
            Long optionId,
            int quantity,
            int stock,
            boolean active,
            String productStatus,
            int price
    ) {
        CartItem item = new CartItem();
        item.setCartItemId(id);
        item.setMemberId(memberId);
        item.setProductOptionId(optionId);
        item.setProductId(optionId + 1000);
        item.setProductName("테스트 상품 " + optionId);
        item.setImageKey("https://example.com/" + optionId + ".jpg");
        item.setColor("DEFAULT");
        item.setSize("M");
        item.setPrice(price);
        item.setQuantity(quantity);
        item.setStockQuantity(stock);
        item.setOptionActive(active);
        item.setProductStatus(productStatus);
        return item;
    }
}
