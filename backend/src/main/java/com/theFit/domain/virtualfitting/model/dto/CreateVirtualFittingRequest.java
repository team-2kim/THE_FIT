package com.theFit.domain.virtualfitting.model.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record CreateVirtualFittingRequest(
        @Schema(description = "가상 피팅에 사용할 상품 ID 목록(1~4개, 입력 순서 유지)",
                example = "[101,205]", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty
        List<@NotNull @Positive Long> productIds
) {
}
