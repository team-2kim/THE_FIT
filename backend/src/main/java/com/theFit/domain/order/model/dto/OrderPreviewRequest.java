package com.theFit.domain.order.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record OrderPreviewRequest(
        @NotNull(message = "주문 유형을 입력해주세요.")
        @Schema(description = "CART: 선택한 장바구니 주문, DIRECT: 바로 구매", example = "CART")
        OrderType orderType,

        @Schema(description = "CART 주문에서 선택한 장바구니 항목 ID 목록. 최대 50개.", example = "[1, 2]")
        List<Long> cartItemIds,

        @Valid
        @Schema(description = "DIRECT 주문에서 선택한 상품 옵션 및 수량. 최대 50개.")
        List<OrderItemRequest> items
) {

    @AssertTrue(message = "CART는 중복 없는 cartItemIds만, DIRECT는 중복 없는 items만 전달해야 합니다.")
    @JsonIgnore
    @Schema(hidden = true)
    public boolean isSelectionValid() {
        return OrderRequestRules.validSelection(orderType, cartItemIds, items);
    }
}
