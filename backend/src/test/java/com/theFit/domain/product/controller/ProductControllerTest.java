package com.theFit.domain.product.controller;

import com.theFit.domain.product.model.dto.*;
import com.theFit.domain.product.model.service.ProductService;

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
                        .value("테스트 셔츠"));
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

    private ProductResponse createProduct() {

        ProductResponse product = new ProductResponse();

        product.setProductId(1L);
        product.setCategoryId(1L);
        product.setStyleId(2L);
        product.setProductName("테스트 셔츠");
        product.setPrice(39000);
        product.setStatus("ON_SALE");
        product.setStockQuantity(10);

        product.setImageUrl(
                "https://example.com/product.jpg"
        );

        return product;
    }
}