package com.theFit.domain.bodyprofile.model.dto;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public record BodyProfileResponse(

        Long memberId,
        Integer surveyVersion,
        JsonNode surveyAnswers,

        String bodyType,
        String recommendedBodyType,
        JsonNode candidateBodyTypes,
        String selectedFittingType,
        String fittingBodyType,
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
                    profile.getBodyType() == null || profile.getHoldReason() != null
                            ? "UNDETERMINED"
                            : "DETERMINED";
        }

        JsonNode typeScores = parseJson(profile.getTypeScores(), jsonMapper);
        List<String> candidates = new ArrayList<>();
        String recommendedBodyType = null;
        String selectedFittingType = null;
        if ("UNDETERMINED".equals(classificationStatus)
                && Integer.valueOf(2).equals(profile.getSurveyVersion())) {
            selectedFittingType = profile.getBodyType();
            List<String> leaders = findLeaders(typeScores);
            if ("INSUFFICIENT_EXCLUSIVE_EVIDENCE".equals(profile.getHoldReason())
                    && leaders.size() == 1) {
                recommendedBodyType = leaders.getFirst();
            } else {
                candidates = leaders;
            }
        }
        String fittingBodyType = profile.getBodyType() == null
                ? recommendedBodyType : profile.getBodyType();

        return new BodyProfileResponse(

                profile.getMemberId(),
                profile.getSurveyVersion(),

                parseJson(
                        profile.getSurveyAnswers(), jsonMapper
                ),

                profile.getBodyType(),
                recommendedBodyType,
                jsonMapper.valueToTree(candidates),
                selectedFittingType,
                fittingBodyType,

                parseJson(
                        profile.getBodyTags(), jsonMapper
                ),

                typeScores,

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

    private static List<String> findLeaders(JsonNode scores) {
        List<String> leaders = new ArrayList<>();
        if (scores == null) {
            return leaders;
        }
        double bestPoints = -1;
        int bestMax = 1;
        for (String type : List.of("STRAIGHT", "WAVE", "NATURAL")) {
            JsonNode score = scores.path(type);
            int max = score.path("maxScore").asInt();
            if (max <= 0) {
                continue;
            }
            double points = score.path("score").asDouble();
            int comparison = Double.compare(points * bestMax, bestPoints * max);
            if (comparison > 0) {
                leaders.clear();
                bestPoints = points;
                bestMax = max;
            }
            if (comparison >= 0) {
                leaders.add(type);
            }
        }
        return leaders;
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
