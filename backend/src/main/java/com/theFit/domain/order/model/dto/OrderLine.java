package com.theFit.domain.order.model.dto;

public record OrderLine(
        Long cartItemId,
        Long productId,
        Long productOptionId,
        String productName,
        String imageKey,
        String color,
        String size,
        Integer unitPrice,
        Integer quantity,
        Integer totalPrice
) {
}
