package com.theFit.domain.virtualfitting.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "가상 피팅 보관 상태")
public record VirtualFittingSaveResponse(
        @Schema(description = "가상 피팅 식별자", example = "501")
        Long fittingId,
        @Schema(description = "보관 여부", example = "true")
        boolean isSaved,
        @Schema(description = "보관 시각", example = "2026-12-16T10:00:00")
        LocalDateTime savedAt
) {
}
