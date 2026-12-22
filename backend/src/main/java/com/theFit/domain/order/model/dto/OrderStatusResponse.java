package com.theFit.domain.order.model.dto;

import java.time.Instant;

public record OrderStatusResponse(
        String orderNumber,
        OrderStatus orderStatus,
        Integer totalAmount,
        Instant paymentExpiresAt,
        Instant paidAt
) {
}
