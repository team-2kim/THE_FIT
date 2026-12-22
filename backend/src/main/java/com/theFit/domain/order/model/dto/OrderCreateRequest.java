package com.theFit.domain.order.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

public record OrderCreateRequest(
        @NotBlank(message = "주문 요청 식별자를 입력해주세요.")
        @Pattern(regexp = "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}",
                message = "orderRequestId는 UUID 형식이어야 합니다.")
        @Schema(description = "재시도 시 동일하게 사용해야 하는 UUID 멱등 키", example = "a4a0d74c-0b8d-4a72-98f3-087b0686b584")
        String orderRequestId,

        @NotNull(message = "주문 유형을 입력해주세요.")
        @Schema(description = "CART 또는 DIRECT", example = "CART")
        OrderType orderType,

        @Schema(description = "CART 주문의 장바구니 항목 ID 목록. 최대 50개.", example = "[1, 2]")
        List<Long> cartItemIds,

        @Valid
        @Schema(description = "DIRECT 주문의 상품 옵션 및 수량. 최대 50개.")
        List<OrderItemRequest> items,

        @NotNull(message = "배송지를 선택해주세요.")
        @Positive(message = "배송지 ID는 양수여야 합니다.")
        @Schema(description = "회원 본인의 배송지 ID", example = "1")
        Long addressId,

        @Size(max = 255, message = "배송 요청사항은 255자 이하여야 합니다.")
        @Schema(description = "선택 배송 요청사항", example = "문 앞에 놓아주세요")
        String deliveryRequest,

        @NotNull(message = "미리보기 최종 금액을 입력해주세요.")
        @PositiveOrZero(message = "예상 금액은 0 이상이어야 합니다.")
        @Schema(description = "가격 변동 확인에만 사용하는 미리보기 최종 금액", example = "129600")
        Integer expectedTotalAmount
) {

    @AssertTrue(message = "CART는 중복 없는 cartItemIds만, DIRECT는 중복 없는 items만 전달해야 합니다.")
    @JsonIgnore
    @Schema(hidden = true)
    public boolean isSelectionValid() {
        return OrderRequestRules.validSelection(orderType, cartItemIds, items);
    }
}
