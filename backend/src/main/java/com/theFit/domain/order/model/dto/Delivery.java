package com.theFit.domain.order.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Delivery {
    private Long deliveryId;
    private Long orderId;
    private DeliveryStatus deliveryStatus;
    private String carrier;
    private String trackingNumber;
    private LocalDateTime shippedAt;
    private LocalDateTime deliveredAt;
}
