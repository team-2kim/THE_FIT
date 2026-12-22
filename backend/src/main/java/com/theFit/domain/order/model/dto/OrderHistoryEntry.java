package com.theFit.domain.order.model.dto;

import java.time.Instant;
import java.util.List;

public record OrderHistoryEntry(
        String orderNumber,
        OrderType orderType,
        OrderStatus orderStatus,
        Integer totalProductAmount,
        Integer shippingFee,
        Integer totalAmount,
        Integer itemCount,
        Long totalQuantity,
        Instant createdAt,
        Instant paidAt,
        Instant paymentExpiresAt,
        DeliveryStatus deliveryStatus,
        List<OrderHistoryItem> items,
        boolean cancelable,
        CancellationStatus cancellationStatus,
        Instant canceledAt,
        Integer cancelAmount,
        String cancelReason,
        String cancelUnavailableReason
) {
}
