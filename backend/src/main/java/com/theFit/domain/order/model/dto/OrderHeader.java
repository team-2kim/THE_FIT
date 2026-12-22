package com.theFit.domain.order.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OrderHeader {

    private Long orderId;
    private String orderNumber;
    private String orderRequestId;
    private String requestFingerprint;
    private Long memberId;
    private OrderType orderType;
    private OrderStatus orderStatus;
    private Integer totalProductAmount;
    private Integer shippingFee;
    private Integer totalAmount;
    private String recipientName;
    private String recipientPhone;
    private String postalCode;
    private String address;
    private String addressDetail;
    private String deliveryRequest;
    private LocalDateTime paymentExpiresAt;
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
