package com.theFit.domain.product.model.service;

import com.theFit.domain.product.model.dao.ProductDao;
import com.theFit.domain.product.model.dto.*;

import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductServiceImplTest {

    private ProductDao productDao;
    private ProductServiceImpl service;

    @BeforeEach
    void setUp() {

        productDao = mock(ProductDao.class);
        service = new ProductServiceImpl(productDao);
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
}