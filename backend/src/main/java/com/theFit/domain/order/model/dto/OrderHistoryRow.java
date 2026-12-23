package com.theFit.domain.order.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OrderHistoryRow {
    private Long orderId;
    private String orderNumber;
    private OrderType orderType;
    private OrderStatus orderStatus;
    private Integer totalProductAmount;
    private Integer shippingFee;
    private Integer totalAmount;
    private LocalDateTime createdAt;
    private LocalDateTime paidAt;
    private LocalDateTime paymentExpiresAt;
    private DeliveryStatus deliveryStatus;
    private String carrier;
    private String trackingNumber;
    private LocalDateTime shippedAt;
    private LocalDateTime deliveredAt;
    private Integer itemCount;
    private Long totalQuantity;
    private String paymentStatus;
    private CancellationStatus cancellationStatus;
    private Integer cancelAmount;
    private String cancelReason;
    private LocalDateTime canceledAt;
}
