package com.theFit.domain.payment.model.dto;

import java.time.OffsetDateTime;

public record TossCancelResponse(
        Integer cancelAmount,
        String cancelReason,
        OffsetDateTime canceledAt,
        String transactionKey,
        String cancelStatus
) {
}
