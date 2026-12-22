package com.theFit.domain.order.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OrderStatusRow {

    private String orderNumber;
    private OrderStatus orderStatus;
    private Integer totalAmount;
    private LocalDateTime paymentExpiresAt;
    private LocalDateTime paidAt;
}
