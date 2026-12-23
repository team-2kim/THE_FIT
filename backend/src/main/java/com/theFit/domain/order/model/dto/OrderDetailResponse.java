package com.theFit.domain.order.model.dto;

import java.time.Instant;
import java.util.List;

public record OrderDetailResponse(
        Long orderId,
        String orderNumber,
        OrderType orderType,
        OrderStatus orderStatus,
        List<OrderDetailItemResponse> items,
        Integer totalProductAmount,
        Integer shippingFee,
        Integer totalAmount,
        String recipientName,
        String recipientPhone,
        String postalCode,
        String address,
        String addressDetail,
        String deliveryRequest,
        Instant paymentExpiresAt,
        Instant createdAt,
        Instant paidAt,
        String paymentMethod,
        String paymentStatus,
        DeliveryStatus deliveryStatus,
        String carrier,
        String trackingNumber,
        Instant shippedAt,
        Instant deliveredAt,
        boolean cancelable,
        CancellationStatus cancellationStatus,
        Instant canceledAt,
        Integer cancelAmount,
        String cancelReason,
        String cancelUnavailableReason
) {
    public OrderDetailResponse(Long orderId, String orderNumber, OrderType orderType, OrderStatus orderStatus,
                               List<OrderDetailItemResponse> items, Integer totalProductAmount, Integer shippingFee,
                               Integer totalAmount, String recipientName, String recipientPhone, String postalCode,
                               String address, String addressDetail, String deliveryRequest, Instant paymentExpiresAt,
                               Instant createdAt, Instant paidAt, String paymentMethod, String paymentStatus,
                               DeliveryStatus deliveryStatus, String carrier, String trackingNumber,
                               Instant shippedAt, Instant deliveredAt) {
        this(orderId, orderNumber, orderType, orderStatus, items, totalProductAmount, shippingFee, totalAmount,
                recipientName, recipientPhone, postalCode, address, addressDetail, deliveryRequest, paymentExpiresAt,
                createdAt, paidAt, paymentMethod, paymentStatus, deliveryStatus, carrier, trackingNumber, shippedAt,
                deliveredAt, false, null, null, null, null, null);
    }
}
