package com.theFit.domain.payment.model.dto;

import jakarta.validation.constraints.Size;

public record PaymentPrepareRequest(@Size(max = 64) String orderNumber) {
}
