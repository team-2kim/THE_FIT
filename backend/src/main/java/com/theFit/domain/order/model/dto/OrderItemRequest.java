package com.theFit.domain.order.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record OrderItemRequest(
        @NotNull(message = "상품 옵션을 선택해주세요.")
        @Positive(message = "상품 옵션 ID는 양수여야 합니다.")
        @Schema(description = "상품 옵션 ID", example = "256")
        Long productOptionId,

        @NotNull(message = "주문 수량을 입력해주세요.")
        @Positive(message = "주문 수량은 1개 이상이어야 합니다.")
        @Schema(description = "주문 수량", example = "1")
        Integer quantity
) {
}
