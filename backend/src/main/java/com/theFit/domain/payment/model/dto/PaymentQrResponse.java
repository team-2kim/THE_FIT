package com.theFit.domain.payment.model.dto;

import java.time.Instant;

public record PaymentQrResponse(
        String orderNumber,
        String paymentUrl,
        Instant qrExpiresAt,
        Instant paymentExpiresAt
) {
}
