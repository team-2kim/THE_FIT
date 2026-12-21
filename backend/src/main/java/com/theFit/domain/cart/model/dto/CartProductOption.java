package com.theFit.domain.cart.model.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CartProductOption {

    private Long productId;
    private Long productOptionId;
    private Integer stockQuantity;
    private Boolean active;
    private String productStatus;
    private String productName;
    private String size;
}
