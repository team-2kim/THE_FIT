package com.theFit.domain.product.controller;

import com.theFit.domain.product.model.dto.ProductResponse;
import com.theFit.domain.product.model.dto.ProductSearchRequest;
import com.theFit.domain.product.model.dto.ProductDetailResponse;
import com.theFit.domain.product.model.dto.ProductPageResponse;
import com.theFit.domain.product.model.service.ProductService;

import com.theFit.global.response.ApiResponse;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@Tag(name = "Products", description = "상품 목록 및 상세 조회")
public class ProductController {

    private final ProductService productService;

    @GetMapping
    @Operation(
            summary = "상품 목록 조회",
            description = "검색, 정렬 및 필터 조건에 맞는 상품을 조회합니다. 재고는 활성 옵션 재고 합계이며 옵션 목록은 상세 조회에서 제공합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "상품 목록 조회 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "검색 또는 필터 입력 오류")
    })
    public ResponseEntity<ApiResponse<List<ProductResponse>>>
    getProducts(
            @Valid @ModelAttribute ProductSearchRequest request
    ) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        productService.getProducts(request)
                )
        );
    }

    @GetMapping("/page")
    @Operation(
            summary = "상품 페이지 조회",
            description = "검색, 정렬 및 필터 조건에 맞는 상품 페이지와 전체 검색 결과 수를 조회합니다. page는 1부터 시작하며 size는 1~100입니다. 품절 상품도 ON_SALE 상태라면 포함됩니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "상품 페이지 조회 성공. totalElements는 현재 검색 조건에 맞는 전체 수이며, totalPages는 전체 페이지 수, hasNext는 다음 페이지 존재 여부입니다.",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ProductPageResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "검색 결과 있음",
                                            value = """
                                                    {"success":true,"data":{"items":[{"productId":530,"productName":"헤리티지 하프 집업","price":59800,"stockQuantity":100,"soldOut":false}],"page":1,"size":24,"totalElements":240,"totalPages":10,"hasNext":true}}
                                                    """
                                    ),
                                    @ExampleObject(
                                            name = "검색 결과 없음",
                                            value = """
                                                    {"success":true,"data":{"items":[],"page":1,"size":24,"totalElements":0,"totalPages":0,"hasNext":false}}
                                                    """
                                    )
                            }
                    )
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 page, size, sort 또는 필터 입력(INVALID_INPUT)")
    })
    public ResponseEntity<ApiResponse<ProductPageResponse>> getProductsPage(
            @Valid @ModelAttribute ProductSearchRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(productService.getProductsPage(request)));
    }

    @GetMapping("/{productId}")
    @Operation(
            summary = "상품 상세 조회",
            description = "상품 정보와 이미지, 활성 옵션별 재고 및 품절 여부를 조회합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "상품 상세 조회 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 상품 ID"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "존재하지 않거나 판매 중단된 상품")
    })
    public ResponseEntity<ApiResponse<ProductDetailResponse>>
    getProduct(
            @Parameter(in = ParameterIn.PATH, required = true, description = "상품 ID", example = "101")
            @PathVariable Long productId
    ) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        productService.getProduct(productId)
                )
        );
    }
}
