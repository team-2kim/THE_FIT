package com.theFit.domain.order.model.dto;

import lombok.Data;

@Data
public class OrderProduct {

    private Long productId;
    private String productName;
    private Integer price;
    private String productStatus;
    private String imageKey;
}
