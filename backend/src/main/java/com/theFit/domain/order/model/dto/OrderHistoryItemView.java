package com.theFit.domain.order.model.dto;

import lombok.Data;

@Data
public class OrderHistoryItemView {
    private Long orderId;
    private Long productId;
    private String productName;
    private String imageKey;
    private String color;
    private String size;
    private Integer quantity;
    private Integer unitPrice;
    private Integer totalPrice;
}
