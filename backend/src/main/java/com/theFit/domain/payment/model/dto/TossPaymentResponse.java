package com.theFit.domain.payment.model.dto;

import java.time.OffsetDateTime;

public record TossPaymentResponse(
        String version,
        String paymentKey,
        String orderId,
        String orderName,
        String status,
        String method,
        String currency,
        Integer totalAmount,
        OffsetDateTime approvedAt
) {
}
