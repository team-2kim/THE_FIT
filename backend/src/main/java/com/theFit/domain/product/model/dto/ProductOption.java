package com.theFit.domain.product.model.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ProductOption {

    private Long productOptionId;
    private Long productId;
    private String color;
    private String size;
    private Integer stockQuantity;
    private Integer displayOrder;
}
