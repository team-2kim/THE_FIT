package com.theFit.domain.product.model.service;

import com.theFit.domain.product.model.dao.ProductDao;
import com.theFit.domain.product.model.dao.ProductOptionDao;
import com.theFit.domain.product.model.dto.*;

import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;

import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductServiceImplTest {

    private ProductDao productDao;
    private ProductOptionDao productOptionDao;
    private ProductServiceImpl service;
    private ProductImageService productImageService;

    @BeforeEach
    void setUp() {

        productDao = mock(ProductDao.class);
        productOptionDao = mock(ProductOptionDao.class);

        productImageService =
                mock(ProductImageService.class);

        service = new ProductServiceImpl(
                productDao,
                productOptionDao,
                productImageService
        );
    }

    @Test
    @DisplayName("상품 목록 조회 성공")
    void getProductsSuccess() {

        ProductResponse product = new ProductResponse();

        product.setProductId(1L);
        product.setProductName("테스트 셔츠");
        product.setPrice(39000);
        product.setStatus("ON_SALE");
        product.setStockQuantity(11L);

        ProductSearchRequest request =
                new ProductSearchRequest(
                        null, null, null,
                        "new", 1, 100
                );

        when(productDao.findProducts(request))
                .thenReturn(List.of(product));

        List<ProductResponse> response =
                service.getProducts(request);

        assertEquals(1, response.size());
        assertEquals("테스트 셔츠",
                response.get(0).getProductName());
        assertEquals(11L, response.get(0).getStockQuantity());
        assertFalse(response.get(0).getSoldOut());
        verifyNoInteractions(productOptionDao);
    }

    @Test
    @DisplayName("상품 페이지와 필터 기준 전체 개수를 반환")
    void getProductsPageSuccess() {
        ProductResponse product = new ProductResponse();
        product.setProductId(24L);
        product.setImageUrl("musinsa/page-image.jpg");
        ProductSearchRequest request = new ProductSearchRequest(
                "셔츠", 1L, 2L, "low", 2, 24
        );
        when(productDao.findProducts(request)).thenReturn(List.of(product));
        when(productDao.countProducts(request)).thenReturn(49L);
        when(productImageService.resolveImageUrl("musinsa/page-image.jpg"))
                .thenReturn("https://example.com/page-image.jpg");

        ProductPageResponse response = service.getProductsPage(request);

        assertEquals(List.of(product), response.items());
        assertEquals(2, response.page());
        assertEquals(24, response.size());
        assertEquals(49L, response.totalElements());
        assertEquals(3, response.totalPages());
        assertTrue(response.hasNext());
        assertEquals("https://example.com/page-image.jpg", response.items().getFirst().getImageUrl());
        verify(productDao).findProducts(request);
        verify(productDao).countProducts(request);
        verifyNoInteractions(productOptionDao);
    }

    @Test
    @DisplayName("마지막 페이지와 마지막 페이지 초과 요청의 hasNext 처리")
    void getProductsPageAtAndAfterLastPage() {
        ProductSearchRequest lastPageRequest = new ProductSearchRequest(
                null, null, null, "new", 2, 24
        );
        when(productDao.findProducts(lastPageRequest)).thenReturn(List.of(new ProductResponse()));
        when(productDao.countProducts(lastPageRequest)).thenReturn(25L);

        ProductPageResponse lastPage = service.getProductsPage(lastPageRequest);
        assertEquals(2, lastPage.totalPages());
        assertFalse(lastPage.hasNext());

        ProductSearchRequest beyondLastPageRequest = new ProductSearchRequest(
                null, null, null, "new", 3, 24
        );
        when(productDao.findProducts(beyondLastPageRequest)).thenReturn(List.of());
        when(productDao.countProducts(beyondLastPageRequest)).thenReturn(25L);

        ProductPageResponse beyondLastPage = service.getProductsPage(beyondLastPageRequest);
        assertTrue(beyondLastPage.items().isEmpty());
        assertEquals(2, beyondLastPage.totalPages());
        assertFalse(beyondLastPage.hasNext());
    }

    @Test
    @DisplayName("검색 결과가 없으면 전체 페이지 수 0 및 다음 페이지 없음")
    void getEmptyProductsPage() {
        ProductSearchRequest request = new ProductSearchRequest(
                "없는 상품", null, null, "new", 1, 24
        );
        when(productDao.findProducts(request)).thenReturn(List.of());
        when(productDao.countProducts(request)).thenReturn(0L);

        ProductPageResponse response = service.getProductsPage(request);

        assertTrue(response.items().isEmpty());
        assertEquals(0L, response.totalElements());
        assertEquals(0, response.totalPages());
        assertFalse(response.hasNext());
    }

    @Test
    @DisplayName("검색 결과가 없는 경우 빈 배열 반환")
    void getEmptyProducts() {

        ProductSearchRequest request =
                new ProductSearchRequest(
                        "존재하지않는상품", null, null,
                        "new", 1, 100
                );

        when(productDao.findProducts(request))
                .thenReturn(List.of());

        assertTrue(service.getProducts(request).isEmpty());
    }

    @Test
    @DisplayName("상품 목록의 활성 옵션 재고 합계가 0이면 품절")
    void getSoldOutProductInList() {
        ProductResponse product = new ProductResponse();
        product.setProductId(4L);
        product.setStockQuantity(0L);

        ProductSearchRequest request = new ProductSearchRequest(
                null, null, null, "new", 1, 100
        );
        when(productDao.findProducts(request)).thenReturn(List.of(product));

        ProductResponse response = service.getProducts(request).getFirst();

        assertEquals(0L, response.getStockQuantity());
        assertTrue(response.getSoldOut());
        verifyNoInteractions(productOptionDao);
    }

    @Test
    @DisplayName("상품 상세 및 이미지 목록 조회 성공")
    void getProductSuccess() {

        ProductResponse product = new ProductResponse();

        product.setProductId(1L);
        product.setProductName("테스트 셔츠");
        product.setPrice(39000);

        when(productDao.findById(1L))
                .thenReturn(product);

        when(productOptionDao.findActiveOptionsByProductId(1L))
                .thenReturn(List.of(
                        createOption(1L, "S", 3, 0),
                        createOption(2L, "M", 0, 1),
                        createOption(3L, "L", 8, 2)
                ));

        when(productDao.findImagesByProductId(1L))
                .thenReturn(List.of(
                        new ProductImageResponse(
                                1L, "main.jpg", 0
                        ),
                        new ProductImageResponse(
                                2L, "detail.jpg", 1
                        )
                ));

        ProductDetailResponse response =
                service.getProduct(1L);

        assertEquals(1L, response.productId());
        assertEquals(11L, response.stockQuantity());
        assertFalse(response.soldOut());
        assertEquals(3, response.options().size());
        assertEquals(3, response.options().get(0).stockQuantity());
        assertFalse(response.options().get(0).soldOut());
        assertTrue(response.options().get(1).soldOut());
        assertEquals("L", response.options().get(2).size());
        assertEquals(2, response.images().size());

        assertEquals(
                0,
                response.images().get(0).displayOrder()
        );
        verify(productOptionDao, times(1))
                .findActiveOptionsByProductId(1L);
    }

    @Test
    @DisplayName("활성 옵션이 없으면 전체 재고 0, 품절, 빈 옵션 배열 반환")
    void getProductWithoutActiveOptions() {
        ProductResponse product = new ProductResponse();
        product.setProductId(2L);
        product.setStockQuantity(100L);

        when(productDao.findById(2L)).thenReturn(product);
        when(productDao.findImagesByProductId(2L)).thenReturn(List.of());
        when(productOptionDao.findActiveOptionsByProductId(2L)).thenReturn(List.of());

        ProductDetailResponse response = service.getProduct(2L);

        assertEquals(0L, response.stockQuantity());
        assertTrue(response.soldOut());
        assertNotNull(response.options());
        assertTrue(response.options().isEmpty());
    }

    @Test
    @DisplayName("전체 활성 옵션이 품절이면 상세 상품도 품절")
    void getSoldOutProduct() {
        ProductResponse product = new ProductResponse();
        product.setProductId(3L);

        when(productDao.findById(3L)).thenReturn(product);
        when(productDao.findImagesByProductId(3L)).thenReturn(List.of());
        when(productOptionDao.findActiveOptionsByProductId(3L))
                .thenReturn(List.of(
                        createOption(10L, "S", 0, 0),
                        createOption(11L, "M", 0, 1)
                ));

        ProductDetailResponse response = service.getProduct(3L);

        assertEquals(0L, response.stockQuantity());
        assertTrue(response.soldOut());
        assertTrue(response.options().stream().allMatch(ProductOptionResponse::soldOut));
    }

    @Test
    @DisplayName("DEFAULT/FREE 단일 옵션 상품도 옵션 배열과 재고 반환")
    void getDefaultFreeSingleOptionProduct() {
        ProductResponse product = new ProductResponse();
        product.setProductId(6L);

        when(productDao.findById(6L)).thenReturn(product);
        when(productDao.findImagesByProductId(6L)).thenReturn(List.of());
        when(productOptionDao.findActiveOptionsByProductId(6L))
                .thenReturn(List.of(createOption(30L, "FREE", 5, 0)));

        ProductDetailResponse response = service.getProduct(6L);

        assertEquals(5L, response.stockQuantity());
        assertFalse(response.soldOut());
        assertEquals(1, response.options().size());
        assertEquals("DEFAULT", response.options().getFirst().color());
        assertEquals("FREE", response.options().getFirst().size());
    }

    @Test
    @DisplayName("옵션 재고 합계가 Integer 범위를 넘으면 Long으로 유지")
    void sumsStockBeyondIntegerRange() {
        ProductResponse product = new ProductResponse();
        product.setProductId(5L);

        when(productDao.findById(5L)).thenReturn(product);
        when(productDao.findImagesByProductId(5L)).thenReturn(List.of());
        when(productOptionDao.findActiveOptionsByProductId(5L))
                .thenReturn(List.of(
                        createOption(20L, "S", 2_000_000_000, 0),
                        createOption(21L, "M", 2_000_000_000, 1)
                ));

        ProductDetailResponse response = service.getProduct(5L);

        assertEquals(4_000_000_000L, response.stockQuantity());
        assertFalse(response.soldOut());
    }

    @Test
    @DisplayName("존재하지 않는 상품 조회 실패")
    void productNotFound() {

        when(productDao.findById(999L))
                .thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.getProduct(999L)
        );

        assertEquals(
                CommonErrorCode.NOT_FOUND,
                exception.getErrorCode()
        );

        verify(productDao, never())
                .findImagesByProductId(anyLong());
        verifyNoInteractions(productOptionDao);
    }

    @Test
    @DisplayName("잘못된 상품 ID 조회 거절")
    void invalidProductId() {

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.getProduct(-1L)
        );

        assertEquals(
                CommonErrorCode.INVALID_INPUT,
                exception.getErrorCode()
        );

        verifyNoInteractions(productDao);
    }

    @Test
    @DisplayName("상품 목록에서 S3 객체 키 대신 접근 가능한 URL 반환")
    void getProductsWithImageUrl() {

        String key = "musinsa/1457560/main.jpg";

        ProductResponse product = new ProductResponse();
        product.setProductId(1L);
        product.setImageUrl(key);

        ProductSearchRequest request =
                new ProductSearchRequest(
                        null, null, null,
                        "new", 1, 100
                );

        when(productDao.findProducts(request))
                .thenReturn(List.of(product));
        when(productImageService.resolveImageUrl(key))
                .thenReturn(
                        "https://example.com/main.jpg?signature=test"
                );

        List<ProductResponse> response =
                service.getProducts(request);

        assertTrue(
                response.get(0).getImageUrl()
                        .startsWith("https://")
        );
    }

    private ProductOption createOption(
            Long optionId,
            String size,
            Integer stockQuantity,
            Integer displayOrder
    ) {
        ProductOption option = new ProductOption();
        option.setProductOptionId(optionId);
        option.setProductId(1L);
        option.setColor("DEFAULT");
        option.setSize(size);
        option.setStockQuantity(stockQuantity);
        option.setDisplayOrder(displayOrder);
        return option;
    }
}
