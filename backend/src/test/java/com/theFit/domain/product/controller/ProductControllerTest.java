package com.theFit.domain.product.controller;

import com.theFit.domain.product.model.dto.*;
import com.theFit.domain.product.model.service.ProductService;

import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    private static final String URL = "/api/products";

    @Test
    @DisplayName("비회원 상품 목록 조회 성공")
    void getProductsSuccess() throws Exception {

        when(productService.getProducts(
                any(ProductSearchRequest.class)
        )).thenReturn(List.of(createProduct()));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].productId").value(1))
                .andExpect(jsonPath("$.data[0].productName")
                        .value("테스트 셔츠"))
                .andExpect(jsonPath("$.data[0].stockQuantity").value(10))
                .andExpect(jsonPath("$.data[0].soldOut").value(false))
                .andExpect(jsonPath("$.data[0].options").doesNotExist());
    }

    @Test
    @DisplayName("상품 검색 및 필터 조건 전달")
    void filterProducts() throws Exception {

        when(productService.getProducts(
                any(ProductSearchRequest.class)
        )).thenReturn(List.of(createProduct()));

        mockMvc.perform(get(URL)
                        .param("q", "셔츠")
                        .param("categoryId", "1")
                        .param("styleId", "2")
                        .param("sort", "low")
                        .param("page", "2")
                        .param("size", "20"))
                .andExpect(status().isOk());

        verify(productService).getProducts(
                new ProductSearchRequest(
                        "셔츠", 1L, 2L,
                        "low", 2, 20
                )
        );
    }

    @Test
    @DisplayName("잘못된 정렬 조건 요청 거절")
    void invalidSort() throws Exception {

        mockMvc.perform(get(URL)
                        .param("sort", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code")
                        .value("INVALID_INPUT"));

        verifyNoInteractions(productService);
    }

    @Test
    @DisplayName("검색 결과가 없으면 HTTP 200 및 빈 배열 반환")
    void emptyProducts() throws Exception {

        when(productService.getProducts(
                any(ProductSearchRequest.class)
        )).thenReturn(List.of());

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    @DisplayName("페이지 전용 API는 상품과 전체 페이지 정보를 반환")
    void getProductsPageSuccess() throws Exception {
        ProductPageResponse page = new ProductPageResponse(
                List.of(createProduct()), 1, 24, 25, 2, true
        );
        when(productService.getProductsPage(any(ProductSearchRequest.class))).thenReturn(page);

        mockMvc.perform(get(URL + "/page")
                        .param("q", "셔츠")
                        .param("categoryId", "1")
                        .param("styleId", "2")
                        .param("sort", "low")
                        .param("page", "1")
                        .param("size", "24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].productId").value(1))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(24))
                .andExpect(jsonPath("$.data.totalElements").value(25))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.hasNext").value(true));

        verify(productService).getProductsPage(new ProductSearchRequest(
                "셔츠", 1L, 2L, "low", 1, 24
        ));
    }

    @Test
    @DisplayName("잘못된 페이지 요청은 400으로 거절")
    void invalidProductPageRequest() throws Exception {
        mockMvc.perform(get(URL + "/page")
                        .param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        mockMvc.perform(get(URL + "/page")
                        .param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(productService);
    }

    private ProductResponse createProduct() {

        ProductResponse product = new ProductResponse();

        product.setProductId(1L);
        product.setCategoryId(1L);
        product.setStyleId(2L);
        product.setProductName("테스트 셔츠");
        product.setPrice(39000);
        product.setStatus("ON_SALE");
        product.setStockQuantity(10L);
        product.setSoldOut(false);

        product.setImageUrl(
                "https://example.com/product.jpg"
        );

        return product;
    }

    @Test
    @DisplayName("비회원 상품 상세 조회 성공")
    void getProductSuccess() throws Exception {

        ProductDetailResponse response =
                ProductDetailResponse.from(
                        createProduct(),
                        List.of(
                                new ProductImageResponse(
                                        1L,
                                        "main.jpg",
                                        0
                                ),
                                new ProductImageResponse(
                                        2L,
                                        "detail.jpg",
                                        1
                                )
                        ),
                        List.of(
                                new ProductOptionResponse(
                                        1L, "DEFAULT", "S", 0, true
                                ),
                                new ProductOptionResponse(
                                        2L, "DEFAULT", "M", 10, false
                                )
                        )
                );

        when(productService.getProduct(1L))
                .thenReturn(response);

        mockMvc.perform(get(URL + "/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productId").value(1))
                .andExpect(jsonPath("$.data.stockQuantity").value(10))
                .andExpect(jsonPath("$.data.soldOut").value(false))
                .andExpect(jsonPath("$.data.options.length()").value(2))
                .andExpect(jsonPath("$.data.options[0].productOptionId").value(1))
                .andExpect(jsonPath("$.data.options[0].soldOut").value(true))
                .andExpect(jsonPath("$.data.options[1].size").value("M"))
                .andExpect(jsonPath("$.data.images.length()").value(2))
                .andExpect(jsonPath("$.data.images[0].displayOrder")
                        .value(0));
    }

    @Test
    @DisplayName("존재하지 않거나 판매 중단된 상품 조회 시 404")
    void getProductNotFound() throws Exception {

        when(productService.getProduct(999L))
                .thenThrow(new BusinessException(
                        CommonErrorCode.NOT_FOUND
                ));

        mockMvc.perform(get(URL + "/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code")
                        .value("NOT_FOUND"));
    }

    @Test
    @DisplayName("Swagger 문서에 상품 재고 및 옵션 필드 설명 포함")
    void productOptionFieldsAreDocumented() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/products'].get.summary")
                        .value("상품 목록 조회"))
                .andExpect(jsonPath("$.paths['/api/products/page'].get.summary")
                        .value("상품 페이지 조회"))
                .andExpect(jsonPath("$.paths['/api/products/{productId}'].get.summary")
                        .value("상품 상세 조회"))
                .andExpect(jsonPath("$.components.schemas.ProductResponse.properties.stockQuantity.description")
                        .value("활성 상품 옵션 재고의 합계"))
                .andExpect(jsonPath("$.components.schemas.ProductResponse.properties.soldOut.description")
                        .value("활성 옵션 재고 합계가 0이면 true"))
                .andExpect(jsonPath("$.components.schemas.ProductDetailResponse.properties.options.description")
                        .value("활성 옵션 목록. 활성 옵션이 없으면 빈 배열"))
                .andExpect(jsonPath("$.components.schemas.ProductOptionResponse.properties.productOptionId.description")
                        .value("상품 옵션 ID"))
                .andExpect(jsonPath("$.components.schemas.ProductOptionResponse.properties.color.description")
                        .value("상품 색상. DEFAULT는 별도 색상 선택 없음"))
                .andExpect(jsonPath("$.components.schemas.ProductOptionResponse.properties.size.type")
                        .value("string"))
                .andExpect(jsonPath("$.components.schemas.ProductOptionResponse.properties.stockQuantity.description")
                        .value("옵션별 판매 가능 재고"))
                .andExpect(jsonPath("$.components.schemas.ProductOptionResponse.properties.soldOut.description")
                        .value("옵션 재고가 0이면 true"));
    }
}
