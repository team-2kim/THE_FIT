package com.theFit.domain.product.model.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class VirtualFittingProductCandidate {
    private Long productId;
    private String productName;
    private Integer price;
    private String status;
    private Integer stockQuantity;
    private String categoryCode;
    private String imageKey;
}
