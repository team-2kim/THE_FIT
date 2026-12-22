package com.theFit.domain.payment.model.dto;

public record PaymentMobileItemResponse(
        String productName,
        String imageUrl,
        String color,
        String size,
        int quantity,
        int unitPrice,
        int totalPrice
) {
}
