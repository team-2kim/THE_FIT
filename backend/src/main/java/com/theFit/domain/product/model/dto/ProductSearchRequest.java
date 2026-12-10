package com.theFit.domain.product.model.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ProductSearchRequest(

        @Size(max = 100)
        String q,

        @Positive
        Long categoryId,

        @Positive
        Long styleId,

        @Pattern(regexp = "new|low|high")
        String sort,

        @Min(1)
        @Max(100000)
        Integer page,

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

    public long getOffset() {

        return (long) (page - 1) * size;
    }

    public String getSearchPattern() {

        if (q == null) {
            return null;
        }

        // LIKE 와일드카드를 일반 문자로 처리
        return "%" + q
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_")
                + "%";
    }
}