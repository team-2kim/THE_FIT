package com.theFit.domain.order.model.dto;

import java.time.Instant;

public record OrderCancellationResponse(
        String orderNumber,
        OrderStatus orderStatus,
        CancellationStatus cancellationStatus,
        Integer cancelAmount,
        String cancelReason,
        Instant requestedAt,
        Instant canceledAt,
        String message
) {
}
