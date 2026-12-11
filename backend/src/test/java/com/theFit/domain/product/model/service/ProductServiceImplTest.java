package com.theFit.domain.product.model.service;

import com.theFit.domain.product.model.dao.ProductDao;
import com.theFit.domain.product.model.dto.*;

import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;

import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductServiceImplTest {

    private ProductDao productDao;
    private ProductServiceImpl service;
    private ProductImageService productImageService;

    @BeforeEach
    void setUp() {

        productDao = mock(ProductDao.class);

        productImageService =
                mock(ProductImageService.class);

        service = new ProductServiceImpl(
                productDao,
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
    @DisplayName("상품 상세 및 이미지 목록 조회 성공")
    void getProductSuccess() {

        ProductResponse product = new ProductResponse();

        product.setProductId(1L);
        product.setProductName("테스트 셔츠");
        product.setPrice(39000);

        when(productDao.findById(1L))
                .thenReturn(product);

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
        assertEquals(2, response.images().size());

        assertEquals(
                0,
                response.images().get(0).displayOrder()
        );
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
}