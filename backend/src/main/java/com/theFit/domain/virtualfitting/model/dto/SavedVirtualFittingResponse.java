package com.theFit.domain.virtualfitting.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "저장된 가상 피팅 요약")
public record SavedVirtualFittingResponse(
        @Schema(description = "가상 피팅 식별자", example = "501")
        Long fittingId,
        @Schema(description = "가상 피팅 상태", example = "COMPLETED")
        String status,
        @Schema(description = "피팅에 사용한 상품")
        List<VirtualFittingResponse.Product> products,
        @Schema(description = "가상 피팅 결과 임시 이미지 URL")
        String resultImageUrl,
        @Schema(description = "AI 모델 버전", example = "VTO_V1")
        String modelVersion,
        @Schema(description = "보관 여부", example = "true")
        boolean isSaved,
        @Schema(description = "보관 시각", example = "2026-12-16T10:00:00")
        LocalDateTime savedAt,
        @Schema(description = "피팅 요청 시각", example = "2026-12-16T09:59:00")
        LocalDateTime createdAt,
        @Schema(description = "피팅 완료 시각", example = "2026-12-16T10:00:00")
        LocalDateTime completedAt
) {
}
