package com.theFit.domain.payment.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PaymentRecord {
    private Long paymentId;
    private Long orderId;
    private Long memberId;
    private String orderNumber;
    private String orderType;
    private String orderStatus;
    private LocalDateTime paymentExpiresAt;
    private Integer orderAmount;
    private String paymentRequestId;
    private String pgOrderId;
    private String paymentProvider;
    private String paymentKey;
    private String paymentMethod;
    private Integer amount;
    private PaymentStatus paymentStatus;
    private Integer reconciliationAttempts;
    private LocalDateTime requestedAt;
    private LocalDateTime approvedAt;
}
