package com.theFit.domain.order.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OrderItemView {

    private Long orderItemId;
    private Long productId;
    private Long productOptionId;
    private Long sourceCartItemId;
    private String productName;
    private String imageKey;
    private String color;
    private String size;
    private Integer unitPrice;
    private Integer quantity;
    private Integer totalPrice;
    private LocalDateTime createdAt;
}
