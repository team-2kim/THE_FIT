package com.theFit.domain.cart.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "장바구니 항목 구매 불가 사유")
public enum CartUnavailableReason {
    PRODUCT_OFF_SALE,
    OPTION_INACTIVE,
    SOLD_OUT,
    INSUFFICIENT_STOCK
}
