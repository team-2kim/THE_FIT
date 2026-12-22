package com.theFit.domain.payment.model.dto;

import com.theFit.domain.order.model.dto.OrderStatus;

import java.time.Instant;

public record PaymentMobileStatusResponse(
        String orderNumber,
        OrderStatus orderStatus,
        PaymentStatus paymentStatus,
        int amount,
        Instant paymentExpiresAt,
        Instant paidAt
) {
}
