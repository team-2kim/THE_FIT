package com.theFit.domain.order.model.dto;

import java.time.Instant;

public record OrderDetailItemResponse(
        Long orderItemId,
        Long productId,
        Long productOptionId,
        Long sourceCartItemId,
        String productName,
        String imageUrl,
        String color,
        String size,
        Integer unitPrice,
        Integer quantity,
        Integer totalPrice,
        Instant createdAt
) {

    public static OrderDetailItemResponse from(OrderItemView item, String imageUrl) {
        return new OrderDetailItemResponse(
                item.getOrderItemId(),
                item.getProductId(),
                item.getProductOptionId(),
                item.getSourceCartItemId(),
                item.getProductName(),
                imageUrl,
                item.getColor(),
                item.getSize(),
                item.getUnitPrice(),
                item.getQuantity(),
                item.getTotalPrice(),
                OrderUtcTime.fromDatabaseUtc(item.getCreatedAt())
        );
    }
}
