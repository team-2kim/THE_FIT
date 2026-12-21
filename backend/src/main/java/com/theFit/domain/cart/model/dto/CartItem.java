package com.theFit.domain.cart.model.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CartItem {

    private Long cartItemId;
    private Long memberId;
    private Long productOptionId;
    private Long productId;
    private String productName;
    private String imageKey;
    private String color;
    private String size;
    private Integer price;
    private Integer quantity;
    private Integer stockQuantity;
    private Boolean optionActive;
    private String productStatus;
}
