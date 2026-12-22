package com.theFit.domain.order.model.dto;

public record OrderHistoryItem(
        Long productId,
        String productName,
        String imageUrl,
        String color,
        String size,
        Integer quantity,
        Integer unitPrice,
        Integer totalPrice
) {
}
