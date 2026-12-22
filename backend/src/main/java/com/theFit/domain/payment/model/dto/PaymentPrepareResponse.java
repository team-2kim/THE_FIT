package com.theFit.domain.payment.model.dto;

public record PaymentPrepareResponse(
        String paymentRequestId,
        String orderId,
        String orderName,
        int amount,
        String currency,
        String method,
        String successUrl,
        String failUrl
) {
}
