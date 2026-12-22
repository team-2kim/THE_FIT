package com.theFit.domain.payment.model.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record TossPaymentResponse(
        String version,
        String paymentKey,
        String orderId,
        String orderName,
        String status,
        String method,
        String currency,
        Integer totalAmount,
        OffsetDateTime approvedAt,
        Integer balanceAmount,
        String transactionKey,
        List<TossCancelResponse> cancels
) {
    public TossPaymentResponse(String version, String paymentKey, String orderId, String orderName,
                               String status, String method, String currency, Integer totalAmount,
                               OffsetDateTime approvedAt) {
        this(version, paymentKey, orderId, orderName, status, method, currency, totalAmount,
                approvedAt, null, null, null);
    }
}
