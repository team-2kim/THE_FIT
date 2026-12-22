package com.theFit.domain.order.model.dto;

public enum OrderStatus {
    PENDING_PAYMENT,
    PAYMENT_PROCESSING,
    PAID,
    PAYMENT_FAILED,
    EXPIRED,
    PREPARING,
    SHIPPING,
    DELIVERED,
    CANCEL_PENDING,
    CANCELED
}
