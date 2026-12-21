package com.theFit.domain.cart.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "장바구니 항목의 최종 수량")
public record CartItemUpdateRequest(

        @Schema(description = "변경 후 최종 수량. 1 이상이며 0은 항목 삭제 API로 처리", example = "3", minimum = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        @Min(1)
        Integer quantity
) {
}
