package com.theFit.domain.virtualfitting.client.dto;

import java.util.List;

public record StylingReportAiResponse(
        Boolean success,
        Data data
) {

    public record Data(
            String requestId,
            Long fittingId,
            String reportVersion,
            String analysisType,
            String summary,
            List<ProductAnalysis> productAnalyses,
            List<String> stylingTips,
            List<String> alternativeSuggestions,
            String modelVersion
    ) {
    }

    public record ProductAnalysis(
            Long productId,
            String suitabilityReason,
            List<String> designElements,
            List<String> considerations
    ) {
    }
}
