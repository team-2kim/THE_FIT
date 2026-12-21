package com.theFit.domain.product.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "상품 옵션 및 옵션별 판매 가능 재고")
public record ProductOptionResponse(

        @Schema(description = "상품 옵션 ID", example = "1001")
        Long productOptionId,

        @Schema(description = "상품 색상. DEFAULT는 별도 색상 선택 없음", example = "DEFAULT")
        String color,

        @Schema(description = "상품 사이즈. 신발 사이즈는 문자열로 반환", example = "M")
        String size,

        @Schema(description = "옵션별 판매 가능 재고", example = "10")
        Integer stockQuantity,

        @Schema(description = "옵션 재고가 0이면 true", example = "false")
        Boolean soldOut

) {

    public static ProductOptionResponse from(ProductOption option) {
        int stockQuantity = option.getStockQuantity() == null
                ? 0
                : option.getStockQuantity();

        return new ProductOptionResponse(
                option.getProductOptionId(),
                option.getColor(),
                option.getSize(),
                stockQuantity,
                stockQuantity == 0
        );
    }
}
