package com.theFit.domain.product.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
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

    @Schema(description = "활성 상품 옵션 재고의 합계", example = "30")
    private Long stockQuantity;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "활성 옵션 재고 합계가 0이면 true", example = "false")
    private Boolean soldOut;

    private String status;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
