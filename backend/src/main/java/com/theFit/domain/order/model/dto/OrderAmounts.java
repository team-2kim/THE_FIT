package com.theFit.domain.order.model.dto;

public record OrderAmounts(
        Integer totalProductAmount,
        Integer shippingFee,
        Integer totalAmount
) {
}
