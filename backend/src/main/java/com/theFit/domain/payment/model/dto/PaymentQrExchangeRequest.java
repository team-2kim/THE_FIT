package com.theFit.domain.payment.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PaymentQrExchangeRequest(
        @NotBlank @Size(min = 40, max = 100) String token
) {
}
