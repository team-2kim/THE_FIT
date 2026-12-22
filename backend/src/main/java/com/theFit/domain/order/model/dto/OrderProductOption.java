package com.theFit.domain.order.model.dto;

import lombok.Data;

@Data
public class OrderProductOption {

    private Long productOptionId;
    private Long productId;
    private String color;
    private String size;
    private Integer stockQuantity;
    private Boolean active;
}
