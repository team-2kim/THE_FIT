package com.theFit.domain.product.model.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
public class ProductResponse {

    private Long productId;

    private Long categoryId;
    private Long styleId;

    private String categoryName;
    private String styleName;

    private String productName;
    private Integer price;
    private String description;

    private String imageUrl;

    private String fit;
    private String length;
    private String neckline;
    private String material;

    private Integer stockQuantity;
    private String status;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}