package com.theFit.domain.virtualfitting.model.dto;

import java.time.LocalDateTime;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "스타일링 리포트 비동기 요청 접수 정보")
public record StylingReportCreateResponse(
        @Schema(description = "대상 가상 피팅 ID", example = "501")
        Long fittingId,
        @Schema(description = "PENDING, PROCESSING 또는 COMPLETED", example = "PENDING")
        String status,
        @Schema(description = "AI 요청 추적 UUID", example = "b2c3d4e5-2222-4222-8222-23456789abcd")
        String requestId,
        @Schema(description = "리포트 요청 시각", example = "2026-12-16T10:00:00")
        LocalDateTime createdAt
) {
}
