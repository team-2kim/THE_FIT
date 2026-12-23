package com.theFit.domain.wishlist.model.service;

import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.service.ProductImageService;
import com.theFit.domain.wishlist.exception.WishlistErrorCode;
import com.theFit.domain.wishlist.model.dao.WishlistDao;
import com.theFit.global.exception.BusinessException;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WishlistServiceImplTest {

    private WishlistDao wishlistDao;
    private ProductImageService productImageService;
    private WishlistServiceImpl service;

    @BeforeEach
    void setUp() {

        wishlistDao = mock(WishlistDao.class);
        productImageService = mock(ProductImageService.class);

        service = new WishlistServiceImpl(
                wishlistDao,
                productImageService
        );
    }

    @Test
    @DisplayName("찜 목록 조회 성공")
    void getWishlistSuccess() {

        ProductResponse product = new ProductResponse();

        product.setProductId(101L);
        product.setProductName("오버핏 셔츠");
        product.setPrice(39000);
        product.setImageUrl("products/101.jpg");
        product.setStatus("ON_SALE");

        when(wishlistDao.findByMemberId(1L))
                .thenReturn(List.of(product));

        when(productImageService.resolveImageUrl(
                "products/101.jpg"
        )).thenReturn("https://example.com/101.jpg");

        List<ProductResponse> result =
                service.getWishlist(1L);

        assertEquals(1, result.size());
        assertEquals(101L, result.get(0).getProductId());
        assertEquals("오버핏 셔츠", result.get(0).getProductName());
        assertEquals(39000, result.get(0).getPrice());
        assertEquals(
                "https://example.com/101.jpg",
                result.get(0).getImageUrl()
        );

        verify(wishlistDao).findByMemberId(1L);

        verify(productImageService)
                .resolveImageUrl("products/101.jpg");
    }

    @Test
    @DisplayName("찜 응답에는 상품 목록 전용 soldOut 필드를 추가하지 않음")
    void wishlistDoesNotExposeProductListSoldOutField() throws Exception {
        ProductResponse product = new ProductResponse();
        product.setProductId(101L);
        product.setStockQuantity(12L);

        when(wishlistDao.findByMemberId(1L)).thenReturn(List.of(product));
        when(productImageService.resolveImageUrl(null)).thenReturn(null);

        ProductResponse result = service.getWishlist(1L).getFirst();
        String json = new ObjectMapper().writeValueAsString(result);

        assertNull(result.getSoldOut());
        assertFalse(json.contains("\"soldOut\""));
    }

    @Test
    @DisplayName("찜한 상품이 없으면 빈 목록 반환")
    void getWishlistEmpty() {

        when(wishlistDao.findByMemberId(1L))
                .thenReturn(List.of());

        List<ProductResponse> result =
                service.getWishlist(1L);

        assertNotNull(result);
        assertTrue(result.isEmpty());

        verify(wishlistDao).findByMemberId(1L);
        verifyNoInteractions(productImageService);
    }

    @Test
    @DisplayName("상품 이미지 URL 변환 실패 시에도 찜 목록 조회 성공")
    void getWishlistImageUrlFailure() {

        ProductResponse product = new ProductResponse();

        product.setProductId(101L);
        product.setProductName("오버핏 셔츠");
        product.setImageUrl("products/101.jpg");

        when(wishlistDao.findByMemberId(1L))
                .thenReturn(List.of(product));

        when(productImageService.resolveImageUrl(
                "products/101.jpg"
        )).thenReturn(null);

        List<ProductResponse> result =
                service.getWishlist(1L);

        assertEquals(1, result.size());
        assertEquals(101L, result.get(0).getProductId());
        assertNull(result.get(0).getImageUrl());

        verify(productImageService)
                .resolveImageUrl("products/101.jpg");
    }

    @Test
    @DisplayName("찜 전체 해제는 인증 회원 ID로 단일 DAO 삭제를 호출")
    void removeAllWishlistsUsesOnlyMemberScopedDelete() {
        service.removeAllWishlists(42L);

        verify(wishlistDao).deleteAllWishlists(42L);
        verifyNoMoreInteractions(wishlistDao);
        verifyNoInteractions(productImageService);
    }

    @Test
    @DisplayName("판매 중인 상품 찜 등록 성공")
    void addWishlistSuccess() {

        when(wishlistDao.findProductStatus(101L))
                .thenReturn("ON_SALE");

        when(wishlistDao.insertWishlist(1L, 101L))
                .thenReturn(1);

        assertDoesNotThrow(
                () -> service.addWishlist(1L, 101L)
        );

        verify(wishlistDao).findProductStatus(101L);
        verify(wishlistDao).insertWishlist(1L, 101L);
    }

    @Test
    @DisplayName("이미 찜한 상품을 다시 등록해도 성공")
    void addWishlistAlreadyExists() {

        when(wishlistDao.findProductStatus(101L))
                .thenReturn("ON_SALE");

        when(wishlistDao.insertWishlist(1L, 101L))
                .thenReturn(0);

        assertDoesNotThrow(
                () -> service.addWishlist(1L, 101L)
        );

        verify(wishlistDao).insertWishlist(1L, 101L);
    }

    @Test
    @DisplayName("존재하지 않는 상품 찜 등록 실패")
    void addWishlistProductNotFound() {

        when(wishlistDao.findProductStatus(999L))
                .thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.addWishlist(1L, 999L)
        );

        assertEquals(
                WishlistErrorCode.PRODUCT_NOT_FOUND,
                exception.getErrorCode()
        );

        verify(wishlistDao, never())
                .insertWishlist(anyLong(), anyLong());
    }

    @Test
    @DisplayName("판매 중단 상품 찜 등록 실패")
    void addWishlistProductNotOnSale() {

        when(wishlistDao.findProductStatus(101L))
                .thenReturn("OFF_SALE");

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.addWishlist(1L, 101L)
        );

        assertEquals(
                WishlistErrorCode.PRODUCT_NOT_ON_SALE,
                exception.getErrorCode()
        );

        verify(wishlistDao, never())
                .insertWishlist(anyLong(), anyLong());
    }

    @Test
    @DisplayName("찜 해제 성공")
    void removeWishlistSuccess() {

        when(wishlistDao.deleteWishlist(1L, 101L))
                .thenReturn(1);

        assertDoesNotThrow(
                () -> service.removeWishlist(1L, 101L)
        );

        verify(wishlistDao).deleteWishlist(1L, 101L);
    }

    @Test
    @DisplayName("찜하지 않은 상품을 해제해도 성공")
    void removeWishlistNotExists() {

        when(wishlistDao.deleteWishlist(1L, 101L))
                .thenReturn(0);

        assertDoesNotThrow(
                () -> service.removeWishlist(1L, 101L)
        );

        verify(wishlistDao).deleteWishlist(1L, 101L);
    }
}
