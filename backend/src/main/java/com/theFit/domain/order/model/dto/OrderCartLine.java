package com.theFit.domain.order.model.dto;

import lombok.Data;

@Data
public class OrderCartLine {

    private Long cartItemId;
    private Long memberId;
    private Long productOptionId;
    private Integer quantity;
}
