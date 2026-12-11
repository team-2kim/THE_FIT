package com.theFit.domain.product.model.dto;

public record ProductImageResponse(

        Long productImageId,
        String imageUrl,
        Integer displayOrder

) {
}