package com.theFit.domain.product.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "상품 상세 및 활성 상품 옵션")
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

        @Schema(description = "활성 상품 옵션 재고의 합계", example = "30")
        Long stockQuantity,

        @Schema(description = "활성 옵션 재고 합계가 0이면 true", example = "false")
        Boolean soldOut,

        String status,

        @Schema(description = "활성 옵션 목록. 활성 옵션이 없으면 빈 배열")
        List<ProductOptionResponse> options,

        LocalDateTime createdAt,
        LocalDateTime updatedAt

) {

    public static ProductDetailResponse from(
            ProductResponse product,
            List<ProductImageResponse> images,
            List<ProductOptionResponse> options
    ) {

        Long stockQuantity = product.getStockQuantity() == null
                ? 0L
                : product.getStockQuantity();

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

                stockQuantity,
                stockQuantity == 0,
                product.getStatus(),
                options == null ? List.of() : List.copyOf(options),

                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
