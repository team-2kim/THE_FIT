package com.theFit.domain.product.model.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ProductDetailResponse(

        Long productId,
        Long categoryId,
        Long styleId,

        String categoryName,
        String styleName,

        String productName,
        Integer price,
        String description,

        String imageUrl,
        List<ProductImageResponse> images,

        String fit,
        String length,
        String neckline,
        String material,

        Integer stockQuantity,
        String status,

        LocalDateTime createdAt,
        LocalDateTime updatedAt

) {

    public static ProductDetailResponse from(
            ProductResponse product,
            List<ProductImageResponse> images
    ) {

        return new ProductDetailResponse(
                product.getProductId(),
                product.getCategoryId(),
                product.getStyleId(),

                product.getCategoryName(),
                product.getStyleName(),

                product.getProductName(),
                product.getPrice(),
                product.getDescription(),

                product.getImageUrl(),
                images,

                product.getFit(),
                product.getLength(),
                product.getNeckline(),
                product.getMaterial(),

                product.getStockQuantity(),
                product.getStatus(),

                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}