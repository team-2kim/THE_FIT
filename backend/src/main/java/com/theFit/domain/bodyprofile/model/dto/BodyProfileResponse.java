package com.theFit.domain.bodyprofile.model.dto;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;

public record BodyProfileResponse(

        Long memberId,
        Integer surveyVersion,
        JsonNode surveyAnswers,

        String bodyType,
        JsonNode bodyTags,
        JsonNode typeScores,
        String analysisText,
        String classificationVersion,
        String classificationStatus,
        String analysisStatus,

        String holdReason,
        String explanationSource,
        String fallbackReason,

        LocalDateTime analyzedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt

) {

    public static BodyProfileResponse from(
            BodyProfile profile,
            JsonMapper jsonMapper
    ) {

        String classificationStatus = null;

        if ("COMPLETED".equals(profile.getAnalysisStatus())) {
            classificationStatus =
                    profile.getBodyType() == null
                            ? "UNDETERMINED"
                            : "DETERMINED";
        }

        return new BodyProfileResponse(

                profile.getMemberId(),
                profile.getSurveyVersion(),

                parseJson(
                        profile.getSurveyAnswers(), jsonMapper
                ),

                profile.getBodyType(),

                parseJson(
                        profile.getBodyTags(), jsonMapper
                ),

                parseJson(
                        profile.getTypeScores(), jsonMapper
                ),

                profile.getAnalysisText(),
                profile.getClassificationVersion(),
                classificationStatus,
                profile.getAnalysisStatus(),

                profile.getHoldReason(),
                profile.getExplanationSource(),
                profile.getFallbackReason(),

                profile.getAnalyzedAt(),
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }

    private static JsonNode parseJson(
            String value,
            JsonMapper jsonMapper
    ) {
        return value == null
                ? null
                : jsonMapper.readTree(value);
    }
}