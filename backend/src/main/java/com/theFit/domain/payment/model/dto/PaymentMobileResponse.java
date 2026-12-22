package com.theFit.domain.payment.model.dto;

import com.theFit.domain.order.model.dto.OrderStatus;

import java.time.Instant;
import java.util.List;

public record PaymentMobileResponse(
        String orderNumber,
        String orderName,
        OrderStatus orderStatus,
        int totalProductAmount,
        int shippingFee,
        int totalAmount,
        // Kept as a compatibility alias for clients that already consume amount.
        int amount,
        String currency,
        Instant paymentExpiresAt,
        Instant paidAt,
        List<PaymentMobileItemResponse> items
) {
}
