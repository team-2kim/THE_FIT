package com.theFit.domain.order.model.dto;

import java.time.Instant;

public record OrderCreateResponse(
        Long orderId,
        String orderNumber,
        OrderStatus orderStatus,
        Integer totalProductAmount,
        Integer shippingFee,
        Integer totalAmount,
        Instant paymentExpiresAt,
        Instant createdAt
) {
}
