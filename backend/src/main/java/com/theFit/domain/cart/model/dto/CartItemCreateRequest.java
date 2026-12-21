package com.theFit.domain.cart.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Schema(description = "장바구니에 추가할 상품 옵션과 수량")
public record CartItemCreateRequest(

        @Schema(description = "상품 옵션 ID", example = "256", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @Positive
        Long productOptionId,

        @Schema(description = "추가할 수량. 같은 옵션이 이미 있으면 기존 수량에 합산", example = "1", minimum = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @Min(1)
        Integer quantity
) {
}
