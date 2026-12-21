package com.theFit.domain.cart.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "일괄 장바구니 등록 결과")
public record CartBatchCreateResponse(

        @Schema(description = "처리한 고유 상품 옵션 수", example = "3")
        Integer itemCount,

        @Schema(description = "이번 요청에서 추가한 총 수량", example = "3")
        Long requestedQuantity
) {
}
