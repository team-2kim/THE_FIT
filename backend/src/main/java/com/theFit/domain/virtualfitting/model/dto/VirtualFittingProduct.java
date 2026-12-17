package com.theFit.domain.virtualfitting.model.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class VirtualFittingProduct {
    private Long fittingId;
    private Long productId;
    private String garmentCategory;
    private Integer displayOrder;
    private String productName;
    private Integer price;
    private String imageKey;
    private String categoryCode;
    private String status;
    private Integer stockQuantity;
    private String styleCode;
    private String description;
    private String fit;
    private String length;
    private String neckline;
    private String material;
}
