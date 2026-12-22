package com.theFit.domain.product.model.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

public record ProductSearchRequest(

        @Schema(description = "상품명 검색어", example = "셔츠", maxLength = 100)
        @Size(max = 100)
        String q,

        @Schema(description = "1차 또는 2차 카테고리 ID", example = "1")
        @Positive
        Long categoryId,

        @Schema(description = "스타일 ID", example = "2")
        @Positive
        Long styleId,

        @Schema(description = "정렬 기준: new(최신순), low(낮은 가격순), high(높은 가격순)", example = "new")
        @Pattern(regexp = "new|low|high")
        String sort,

        @Schema(description = "페이지 번호(1부터 시작)", example = "1", minimum = "1", maximum = "100000")
        @Min(1)
        @Max(100000)
        Integer page,

        @Schema(description = "페이지 크기(1~100)", example = "24", minimum = "1", maximum = "100")
        @Min(1)
        @Max(100)
        Integer size

) {

    public ProductSearchRequest {

        if (q != null) {
            q = q.trim();

            if (q.isEmpty()) {
                q = null;
            }
        }

        if (sort == null) {
            sort = "new";
        }

        if (page == null) {
            page = 1;
        }

        if (size == null) {
            size = 100;
        }
    }

    public long offset() {

        return (long) (page - 1) * size;
    }

    public String searchPattern() {

        if (q == null) {
            return null;
        }

        return "%" + q
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_")
                + "%";
    }
}
