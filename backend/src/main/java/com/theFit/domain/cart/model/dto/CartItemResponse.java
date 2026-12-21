package com.theFit.domain.cart.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "장바구니 상품 옵션 항목")
public record CartItemResponse(

        @Schema(description = "장바구니 항목 ID", example = "1")
        Long cartItemId,

        @Schema(description = "상품 ID", example = "1")
        Long productId,

        @Schema(description = "상품 옵션 ID", example = "256")
        Long productOptionId,

        @Schema(description = "상품명", example = "오버핏 셔츠")
        String productName,

        @Schema(description = "대표 이미지 URL. URL 생성에 실패하거나 이미지가 없으면 null", example = "https://example.com/product.jpg")
        String imageUrl,

        @Schema(description = "상품 색상", example = "DEFAULT")
        String color,

        @Schema(description = "상품 사이즈. 신발 사이즈도 문자열로 반환", example = "M")
        String size,

        @Schema(description = "현재 상품 판매 가격", example = "39000")
        Integer price,

        @Schema(description = "장바구니 수량", example = "2")
        Integer quantity,

        @Schema(description = "옵션의 현재 판매 가능 재고", example = "3")
        Integer stockQuantity,

        @Schema(description = "현재 가격과 장바구니 수량의 곱", example = "78000")
        Long totalPrice,

        @Schema(description = "옵션 재고가 0이면 true", example = "false")
        Boolean soldOut,

        @Schema(description = "현재 주문 가능한 항목인지 여부", example = "true")
        Boolean purchasable,

        @Schema(description = "구매 불가 사유. 구매 가능하면 null", example = "INSUFFICIENT_STOCK", nullable = true)
        CartUnavailableReason unavailableReason
) {
}
