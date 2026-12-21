package com.theFit.domain.cart.model.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CartProductOption {

    private Long productOptionId;
    private Integer stockQuantity;
    private Boolean active;
    private String productStatus;
}
