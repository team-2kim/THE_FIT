package com.theFit.domain.cart.model.service;

import com.theFit.domain.cart.exception.CartErrorCode;
import com.theFit.domain.cart.model.dao.CartDao;
import com.theFit.domain.cart.model.dto.CartBatchCreateRequest;
import com.theFit.domain.cart.model.dto.CartItem;
import com.theFit.domain.cart.model.dto.CartItemCreateRequest;
import com.theFit.domain.cart.model.dto.CartProductOption;
import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CartBatchServiceImplTest {

    private CartDao cartDao;
    private CartServiceImpl service;

    @BeforeEach
    void setUp() {
        cartDao = mock(CartDao.class);
        service = new CartServiceImpl(cartDao, mock(ProductImageService.class));
    }

    @Test
    @DisplayName("옵션과 기존 장바구니 행을 productOptionId 오름차순으로 잠근 뒤 일괄 반영")
    void locksOptionsAndCartRowsInAscendingOptionIdThenMerges() {
        CartProductOption shirt = option(100L, 5, true, "ON_SALE", "셔츠", "M");
        shirt.setProductId(30L);
        CartProductOption pants = option(200L, 5, true, "ON_SALE", "바지", "L");
        pants.setProductId(10L);
        CartProductOption shoes = option(300L, 5, true, "ON_SALE", "신발", "250");
        shoes.setProductId(20L);
        when(cartDao.findProductOptionForUpdate(100L)).thenReturn(shirt);
        when(cartDao.findProductOptionForUpdate(200L)).thenReturn(pants);
        when(cartDao.findProductOptionForUpdate(300L)).thenReturn(shoes);
        when(cartDao.findProductForUpdate(10L)).thenReturn(product(10L, "바지", "ON_SALE"));
        when(cartDao.findProductForUpdate(20L)).thenReturn(product(20L, "신발", "ON_SALE"));
        when(cartDao.findProductForUpdate(30L)).thenReturn(product(30L, "셔츠", "ON_SALE"));
        when(cartDao.findByMemberAndProductOptionForUpdate(7L, 100L))
                .thenReturn(item(11L, 7L, 100L, 1));
        when(cartDao.findByMemberAndProductOptionForUpdate(7L, 200L)).thenReturn(null);
        when(cartDao.findByMemberAndProductOptionForUpdate(7L, 300L)).thenReturn(null);
        when(cartDao.updateQuantity(7L, 11L, 3)).thenReturn(1);
        when(cartDao.insert(any(CartItem.class))).thenAnswer(invocation -> {
            CartItem inserted = invocation.getArgument(0);
            inserted.setCartItemId(inserted.getProductOptionId() + 1000);
            return 1;
        });

        var result = service.addItemsBatch(7L, new CartBatchCreateRequest(List.of(
                new CartItemCreateRequest(300L, 1),
                new CartItemCreateRequest(100L, 2),
                new CartItemCreateRequest(200L, 1)
        )));

        assertEquals(3, result.itemCount());
        assertEquals(4L, result.requestedQuantity());
        InOrder ordered = inOrder(cartDao);
        ordered.verify(cartDao).findProductOptionForUpdate(100L);
        ordered.verify(cartDao).findProductOptionForUpdate(200L);
        ordered.verify(cartDao).findProductOptionForUpdate(300L);
        ordered.verify(cartDao).findProductForUpdate(10L);
        ordered.verify(cartDao).findProductForUpdate(20L);
        ordered.verify(cartDao).findProductForUpdate(30L);
        ordered.verify(cartDao).findByMemberAndProductOptionForUpdate(7L, 100L);
        ordered.verify(cartDao).findByMemberAndProductOptionForUpdate(7L, 200L);
        ordered.verify(cartDao).findByMemberAndProductOptionForUpdate(7L, 300L);
        ordered.verify(cartDao).updateQuantity(7L, 11L, 3);
        verify(cartDao, times(2)).insert(any(CartItem.class));
    }

    @Test
    @DisplayName("중복 옵션 ID와 빈 요청은 DB 조회 전에 입력 오류로 거절")
    void rejectsDuplicateOrEmptyItemsBeforeDatabaseAccess() {
        BusinessException duplicate = assertThrows(BusinessException.class, () ->
                service.addItemsBatch(7L, new CartBatchCreateRequest(List.of(
                        new CartItemCreateRequest(100L, 1),
                        new CartItemCreateRequest(100L, 2)
                ))));
        BusinessException empty = assertThrows(BusinessException.class, () ->
                service.addItemsBatch(7L, new CartBatchCreateRequest(List.of())));

        assertEquals(CommonErrorCode.INVALID_INPUT, duplicate.getErrorCode());
        assertEquals(CommonErrorCode.INVALID_INPUT, empty.getErrorCode());
        verifyNoInteractions(cartDao);
    }

    @Test
    @DisplayName("최대 요청 항목 수를 넘으면 어떤 옵션도 잠그지 않음")
    void rejectsMoreThanTwentyItemsBeforeLocking() {
        List<CartItemCreateRequest> items = java.util.stream.LongStream.rangeClosed(1, 21)
                .mapToObj(id -> new CartItemCreateRequest(id, 1))
                .toList();

        BusinessException exception = assertThrows(BusinessException.class, () ->
                service.addItemsBatch(7L, new CartBatchCreateRequest(items)));

        assertEquals(CommonErrorCode.INVALID_INPUT, exception.getErrorCode());
        verifyNoInteractions(cartDao);
    }

    @Test
    @DisplayName("후속 옵션이 비활성이면 실패한 상품과 사이즈를 반환하고 쓰기는 시작하지 않음")
    void reportsUnavailableOptionContextBeforeWrites() {
        when(cartDao.findProductOptionForUpdate(100L))
                .thenReturn(option(100L, 5, true, "ON_SALE", "셔츠", "M"));
        when(cartDao.findProductOptionForUpdate(200L))
                .thenReturn(option(200L, 5, false, "ON_SALE", "바지", "L"));
        when(cartDao.findProductForUpdate(1100L)).thenReturn(product(1100L, "셔츠", "ON_SALE"));
        when(cartDao.findProductForUpdate(1200L)).thenReturn(product(1200L, "바지", "ON_SALE"));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                service.addItemsBatch(7L, new CartBatchCreateRequest(List.of(
                        new CartItemCreateRequest(100L, 1),
                        new CartItemCreateRequest(200L, 1)
                ))));

        assertEquals(CartErrorCode.PRODUCT_OPTION_INACTIVE.getCode(), exception.getErrorCode().getCode());
        assertTrue(exception.getErrorCode().getMessage().contains("바지"));
        assertTrue(exception.getErrorCode().getMessage().contains("사이즈 L"));
        verify(cartDao, never()).findByMemberAndProductOptionForUpdate(anyLong(), anyLong());
        verify(cartDao, never()).insert(any());
        verify(cartDao, never()).updateQuantity(anyLong(), anyLong(), anyInt());
    }

    @Test
    @DisplayName("존재하지 않거나 판매 중단 또는 품절인 배치 옵션은 쓰기 전에 거절")
    void rejectsMissingOffSaleAndSoldOutBatchOptions() {
        when(cartDao.findProductOptionForUpdate(100L)).thenReturn(null);
        when(cartDao.findProductOptionForUpdate(200L))
                .thenReturn(option(200L, 5, true, "ON_SALE", "판매중단 셔츠", "M"));
        when(cartDao.findProductForUpdate(1200L)).thenReturn(product(1200L, "판매중단 셔츠", "OFF_SALE"));
        when(cartDao.findProductOptionForUpdate(300L))
                .thenReturn(option(300L, 0, true, "ON_SALE", "품절 바지", "L"));
        when(cartDao.findProductForUpdate(1300L)).thenReturn(product(1300L, "품절 바지", "ON_SALE"));

        BusinessException missing = assertThrows(BusinessException.class, () -> service.addItemsBatch(
                7L, new CartBatchCreateRequest(List.of(new CartItemCreateRequest(100L, 1)))
        ));
        BusinessException offSale = assertThrows(BusinessException.class, () -> service.addItemsBatch(
                7L, new CartBatchCreateRequest(List.of(new CartItemCreateRequest(200L, 1)))
        ));
        BusinessException soldOut = assertThrows(BusinessException.class, () -> service.addItemsBatch(
                7L, new CartBatchCreateRequest(List.of(new CartItemCreateRequest(300L, 1)))
        ));

        assertEquals(CartErrorCode.PRODUCT_OPTION_NOT_FOUND.getCode(), missing.getErrorCode().getCode());
        assertEquals(CartErrorCode.PRODUCT_NOT_ON_SALE.getCode(), offSale.getErrorCode().getCode());
        assertEquals(CartErrorCode.PRODUCT_OUT_OF_STOCK.getCode(), soldOut.getErrorCode().getCode());
        assertTrue(offSale.getErrorCode().getMessage().contains("판매중단 셔츠"));
        assertTrue(soldOut.getErrorCode().getMessage().contains("사이즈 L"));
        verify(cartDao, never()).findByMemberAndProductOptionForUpdate(anyLong(), anyLong());
        verify(cartDao, never()).insert(any());
        verify(cartDao, never()).updateQuantity(anyLong(), anyLong(), anyInt());
    }

    @Test
    @DisplayName("기존 장바구니 수량과 추가 수량 합계가 재고를 넘으면 쓰지 않음")
    void validatesExistingQuantityBeforeAnyBatchWrite() {
        when(cartDao.findProductOptionForUpdate(100L))
                .thenReturn(option(100L, 3, true, "ON_SALE", "셔츠", "M"));
        when(cartDao.findProductOptionForUpdate(200L))
                .thenReturn(option(200L, 4, true, "ON_SALE", "바지", "L"));
        when(cartDao.findProductForUpdate(1100L)).thenReturn(product(1100L, "셔츠", "ON_SALE"));
        when(cartDao.findProductForUpdate(1200L)).thenReturn(product(1200L, "바지", "ON_SALE"));
        when(cartDao.findByMemberAndProductOptionForUpdate(7L, 100L))
                .thenReturn(item(11L, 7L, 100L, 2));
        when(cartDao.findByMemberAndProductOptionForUpdate(7L, 200L)).thenReturn(null);

        BusinessException exception = assertThrows(BusinessException.class, () ->
                service.addItemsBatch(7L, new CartBatchCreateRequest(List.of(
                        new CartItemCreateRequest(200L, 1),
                        new CartItemCreateRequest(100L, 2)
                ))));

        assertEquals(CartErrorCode.INSUFFICIENT_STOCK.getCode(), exception.getErrorCode().getCode());
        assertTrue(exception.getErrorCode().getMessage().contains("셔츠"));
        verify(cartDao, never()).insert(any());
        verify(cartDao, never()).updateQuantity(anyLong(), anyLong(), anyInt());
    }

    private static CartProductOption option(
            Long id,
            int stock,
            boolean active,
            String productStatus,
            String productName,
            String size
    ) {
        CartProductOption option = new CartProductOption();
        option.setProductOptionId(id);
        option.setProductId(id + 1000);
        option.setStockQuantity(stock);
        option.setActive(active);
        option.setProductStatus(productStatus);
        option.setProductName(productName);
        option.setSize(size);
        return option;
    }

    private static CartProductOption product(Long id, String name, String status) {
        CartProductOption product = new CartProductOption();
        product.setProductId(id);
        product.setProductName(name);
        product.setProductStatus(status);
        return product;
    }

    private static CartItem item(Long id, Long memberId, Long optionId, int quantity) {
        CartItem item = new CartItem();
        item.setCartItemId(id);
        item.setMemberId(memberId);
        item.setProductOptionId(optionId);
        item.setQuantity(quantity);
        return item;
    }
}
