package com.theFit.domain.product.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "상품 검색 결과 페이지")
public record ProductPageResponse(
        @Schema(description = "현재 페이지의 상품 목록")
        List<ProductResponse> items,
        @Schema(description = "현재 페이지 번호(1부터 시작)", example = "1")
        int page,
        @Schema(description = "요청한 페이지 크기", example = "24")
        int size,
        @Schema(description = "검색 조건에 해당하는 전체 상품 수", example = "240")
        long totalElements,
        @Schema(description = "검색 조건에 해당하는 전체 페이지 수", example = "10")
        int totalPages,
        @Schema(description = "다음 페이지 존재 여부", example = "true")
        boolean hasNext
) {
}
