package com.theFit.domain.order.model.dto;

public record OrderPreviewItemResponse(
        Long productId,
        Long productOptionId,
        Long cartItemId,
        String productName,
        String imageUrl,
        String color,
        String size,
        Integer unitPrice,
        Integer quantity,
        Integer totalPrice
) {

    public static OrderPreviewItemResponse from(OrderLine line, String imageUrl) {
        return new OrderPreviewItemResponse(
                line.productId(),
                line.productOptionId(),
                line.cartItemId(),
                line.productName(),
                imageUrl,
                line.color(),
                line.size(),
                line.unitPrice(),
                line.quantity(),
                line.totalPrice()
        );
    }
}
