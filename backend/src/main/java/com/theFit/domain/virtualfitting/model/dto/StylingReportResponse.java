package com.theFit.domain.virtualfitting.model.dto;

import com.theFit.domain.virtualfitting.client.dto.StylingReportAiResponse;
import com.theFit.domain.virtualfitting.exception.VirtualFittingErrorCode;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "스타일링 리포트 상태 및 분석 결과")
public record StylingReportResponse(
        @Schema(description = "대상 가상 피팅 ID", example = "501")
        Long fittingId,
        @Schema(description = "PENDING, PROCESSING, COMPLETED 또는 FAILED", example = "COMPLETED")
        String status,
        @Schema(description = "PERSONALIZED 또는 GENERAL", example = "PERSONALIZED")
        String analysisType,
        @Schema(description = "전체 코디 분석 요약")
        String summary,
        @Schema(description = "상품별 어울림 분석 및 디자인 요소")
        List<StylingReportAiResponse.ProductAnalysis> productAnalyses,
        @Schema(description = "스타일링 팁")
        List<String> stylingTips,
        @Schema(description = "대체 상품 및 코디 제안")
        List<String> alternativeSuggestions,
        @Schema(description = "AI 응답 스키마 버전", example = "STYLING_REPORT_V1")
        String reportVersion,
        @Schema(description = "AI 모델 버전", example = "STYLE_V1")
        String modelVersion,
        @Schema(description = "FAILED 상태의 비동기 오류 코드", example = "STYLING_REPORT_TIMEOUT")
        String errorCode,
        @Schema(description = "요청 시각", example = "2026-12-16T10:00:00")
        LocalDateTime createdAt,
        @Schema(description = "완료 또는 실패 시각", example = "2026-12-16T10:00:30")
        LocalDateTime completedAt
) {
    public static StylingReportResponse from(StylingReportRecord record, JsonMapper mapper) {
        return new StylingReportResponse(
                record.getFittingId(),
                record.getStatus(),
                record.getAnalysisType(),
                record.getSummary(),
                parseAnalyses(record.getProductAnalyses(), mapper),
                parseStrings(record.getStylingTips(), mapper),
                parseStrings(record.getAlternativeSuggestions(), mapper),
                record.getReportVersion(),
                record.getModelVersion(),
                record.getErrorCode(),
                record.getCreatedAt(),
                record.getCompletedAt()
        );
    }

    private static List<StylingReportAiResponse.ProductAnalysis> parseAnalyses(
            String json,
            JsonMapper mapper
    ) {
        if (json == null) return null;
        try {
            JsonNode values = mapper.readTree(json);
            if (!values.isArray()) throw new IllegalArgumentException();
            List<StylingReportAiResponse.ProductAnalysis> result = new ArrayList<>();
            for (JsonNode value : values) {
                result.add(mapper.treeToValue(value, StylingReportAiResponse.ProductAnalysis.class));
            }
            return List.copyOf(result);
        } catch (RuntimeException exception) {
            throw new BusinessException(VirtualFittingErrorCode.INVALID_GENERATED_REPORT);
        }
    }

    private static List<String> parseStrings(String json, JsonMapper mapper) {
        if (json == null) return null;
        try {
            JsonNode values = mapper.readTree(json);
            if (!values.isArray()) throw new IllegalArgumentException();
            List<String> result = new ArrayList<>();
            for (JsonNode value : values) {
                if (!value.isString()) throw new IllegalArgumentException();
                result.add(value.asString());
            }
            return List.copyOf(result);
        } catch (RuntimeException exception) {
            throw new BusinessException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }
    }
}
