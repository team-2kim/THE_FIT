package com.theFit.domain.virtualfitting.model.dto;

import java.time.LocalDateTime;
import io.swagger.v3.oas.annotations.media.Schema;

public record CreateVirtualFittingResponse(
        @Schema(description = "가상 피팅 식별자", example = "501")
        Long fittingId,
        @Schema(description = "접수 상태. 신규 요청은 PENDING, 중복 진행 요청은 기존 PENDING/PROCESSING", example = "PENDING")
        String status,
        @Schema(description = "요청 생성 시각", example = "2026-12-16T00:00:00")
        LocalDateTime createdAt
) {
}
