package com.theFit.domain.payment.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PaymentQrRequest(
        @NotBlank @Size(max = 64) String orderNumber
) {
}
