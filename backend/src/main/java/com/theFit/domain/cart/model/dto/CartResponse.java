package com.theFit.domain.cart.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "회원 장바구니 및 합계")
public record CartResponse(

        @Schema(description = "장바구니 항목 목록", requiredMode = Schema.RequiredMode.REQUIRED)
        List<CartItemResponse> items,

        @Schema(description = "장바구니 항목 수", example = "1")
        Integer itemCount,

        @Schema(description = "전체 장바구니 수량", example = "2")
        Long totalQuantity,

        @Schema(description = "구매 가능한 항목만 포함한 총 금액", example = "78000")
        Long totalPrice
) {
}
