package com.theFit.domain.order.model.dto;

public record OrderCreateResult(
        OrderCreateResponse order,
        boolean replayed
) {
}
