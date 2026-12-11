package com.theFit.domain.category.model.dto;

public record CategoryResponse(

        Long categoryId,
        Long parentCategoryId,
        String categoryName,
        String categoryCode

) {
}