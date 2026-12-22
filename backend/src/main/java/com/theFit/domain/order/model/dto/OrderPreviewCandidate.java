package com.theFit.domain.order.model.dto;

import lombok.Data;

@Data
public class OrderPreviewCandidate {

    private Long cartItemId;
    private Long productOptionId;
    private Long productId;
    private String productName;
    private String productStatus;
    private Integer price;
    private String imageKey;
    private String color;
    private String size;
    private Integer stockQuantity;
    private Boolean active;
    private Integer quantity;
}
