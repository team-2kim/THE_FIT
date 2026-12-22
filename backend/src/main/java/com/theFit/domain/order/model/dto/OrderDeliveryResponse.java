package com.theFit.domain.order.model.dto;

import java.time.Instant;

public record OrderDeliveryResponse(
        String orderNumber,
        OrderStatus orderStatus,
        DeliveryStatus deliveryStatus,
        String carrier,
        String trackingNumber,
        Instant shippedAt,
        Instant deliveredAt
) {
}
