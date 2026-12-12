package com.theFit.domain.bodyprofile.model.dto;

import java.util.List;
import java.util.Map;

public record AiBodyAnalysisResponse(

        Boolean success,
        Data data

) {

    public record Data(

            String requestId,
            Integer surveyVersion,
            String classificationVersion,
            String classificationStatus,
            String bodyType,
            List<String> bodyTags,
            Map<String, TypeScore> typeScores,
            String analysisText,
            String holdReason,
            String explanationSource,
            String fallbackReason,
            String recommendedBodyType,
            List<String> candidateBodyTypes

    ) {
    }

    public record TypeScore(

            Number score,
            Integer maxScore,
            Double normalizedScore,
            Integer exclusiveEvidenceCount

    ) {
    }
}