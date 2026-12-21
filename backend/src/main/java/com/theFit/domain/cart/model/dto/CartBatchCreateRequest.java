package com.theFit.domain.cart.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "일괄 장바구니 등록 요청")
public record CartBatchCreateRequest(
        @Schema(
                description = "등록할 상품 옵션 목록. 중복 옵션 ID는 허용하지 않으며 최대 20개입니다.",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        @ArraySchema(
                minItems = 1,
                maxItems = CartBatchCreateRequest.MAX_ITEMS,
                schema = @Schema(implementation = CartItemCreateRequest.class)
        )
        @NotEmpty
        @Size(max = CartBatchCreateRequest.MAX_ITEMS)
        List<@NotNull @Valid CartItemCreateRequest> items
) {
    public static final int MAX_ITEMS = 20;
}
