package com.theFit.domain.order.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OrderCancelRequest(
        @NotBlank @Size(max = 36) String cancellationRequestId,
        @NotBlank @Size(max = 200) String cancelReason
) {
}
