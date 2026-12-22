package com.theFit.domain.payment.model.dto;

import java.time.Instant;

public record PaymentMobileSessionResponse(String orderNumber, Instant expiresAt) {
}
