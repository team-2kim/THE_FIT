package com.theFit.domain.order.model.dto;

public record OrderItemWrite(
        Long orderId,
        Long productOptionId,
        Long sourceCartItemId,
        String productName,
        String imageUrl,
        String color,
        String size,
        Integer unitPrice,
        Integer quantity,
        Integer totalPrice
) {
}
