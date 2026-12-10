package com.theFit.domain.bodyprofile.client;

import com.theFit.domain.bodyprofile.exception.BodyProfileErrorCode;
import com.theFit.domain.bodyprofile.model.dto.AiBodyAnalysisRequest;
import com.theFit.domain.bodyprofile.model.dto.AiBodyAnalysisResponse;

import com.theFit.global.exception.BusinessException;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.Set;

@Component
public class BodyAnalysisClient {

    private final RestClient aiRestClient;

    private static final Set<String> BODY_TYPES =
            Set.of("STRAIGHT", "WAVE", "NATURAL");

    private static final Set<String> HOLD_REASONS =
            Set.of(
                    "NO_SCORING_EVIDENCE",
                    "TIED_SCORE",
                    "INSUFFICIENT_EXCLUSIVE_EVIDENCE"
            );

    private static final Set<String> FALLBACK_REASONS =
            Set.of(
                    "ANALYSIS_UNDETERMINED",
                    "GENERATION_TIMEOUT",
                    "GENERATION_FAILED",
                    "INVALID_GENERATED_TEXT"
            );

    private static final Map<String, Integer> MAX_SCORES =
            Map.of(
                    "STRAIGHT", 6,
                    "WAVE", 6,
                    "NATURAL", 3
            );

    public BodyAnalysisClient(
            @Qualifier("aiRestClient")
            RestClient aiRestClient
    ) {
        this.aiRestClient = aiRestClient;
    }

    public AiBodyAnalysisResponse.Data analyze(
            AiBodyAnalysisRequest request
    ) {

        AiBodyAnalysisResponse response;

        try {

            response = aiRestClient.post()
                    .uri("/internal/v1/body-analyses")
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(AiBodyAnalysisResponse.class);

        } catch (ResourceAccessException e) {

            throw new BusinessException(
                    BodyProfileErrorCode.AI_SERVER_UNAVAILABLE
            );

        } catch (RestClientException e) {

            throw new BusinessException(
                    BodyProfileErrorCode.AI_SERVER_ERROR
            );
        }

        validateResponse(request, response);

        return response.data();
    }

    // AI 응답 검증
    private void validateResponse(
            AiBodyAnalysisRequest request,
            AiBodyAnalysisResponse response
    ) {

        if (response == null
                || !Boolean.TRUE.equals(response.success())
                || response.data() == null) {
            invalidResponse();
        }

        AiBodyAnalysisResponse.Data data = response.data();

        // 요청 식별자 및 설문 버전 검증
        if (!request.requestId().equals(data.requestId())
                || !request.surveyVersion()
                .equals(data.surveyVersion())) {
            invalidResponse();
        }

        // 필수 응답값 검증
        if (!"BODY_RULE_V1".equals(
                data.classificationVersion()
        )
                || data.analysisText() == null
                || data.analysisText().isBlank()
                || data.bodyTags() == null
                || data.typeScores() == null) {
            invalidResponse();
        }

        if (data.bodyTags().stream()
                .anyMatch(tag ->
                        tag == null || tag.isBlank()
                )) {
            invalidResponse();
        }

        // 체형 판정 결과 검증
        if ("DETERMINED".equals(
                data.classificationStatus()
        )) {

            if (data.bodyType() == null
                    || !BODY_TYPES.contains(data.bodyType())
                    || data.holdReason() != null) {
                invalidResponse();
            }

        } else if ("UNDETERMINED".equals(
                data.classificationStatus()
        )) {

            if (data.bodyType() != null
                    || data.holdReason() == null
                    || !HOLD_REASONS.contains(
                    data.holdReason()
            )) {
                invalidResponse();
            }

        } else {
            invalidResponse();
        }

        // 분석 설명 생성 방식 검증
        if ("GEMINI".equals(data.explanationSource())) {

            if (data.fallbackReason() != null
                    || !"DETERMINED".equals(
                    data.classificationStatus()
            )) {
                invalidResponse();
            }

        } else if ("TEMPLATE".equals(
                data.explanationSource()
        )) {

            if (data.fallbackReason() == null
                    || !FALLBACK_REASONS.contains(
                    data.fallbackReason()
            )) {
                invalidResponse();
            }

            boolean undetermined = "UNDETERMINED".equals(
                    data.classificationStatus()
            );

            if (undetermined != "ANALYSIS_UNDETERMINED"
                    .equals(data.fallbackReason())) {
                invalidResponse();
            }

        } else {
            invalidResponse();
        }

        // 유형별 점수 검증
        if (!data.typeScores().keySet()
                .equals(BODY_TYPES)) {
            invalidResponse();
        }

        for (String type : BODY_TYPES) {

            AiBodyAnalysisResponse.TypeScore score =
                    data.typeScores().get(type);

            if (score == null
                    || score.score() == null
                    || score.maxScore() == null
                    || score.normalizedScore() == null
                    || score.exclusiveEvidenceCount() == null) {
                invalidResponse();
            }

            if (!MAX_SCORES.get(type).equals(score.maxScore())
                    || score.score() < 0
                    || score.score() > score.maxScore()
                    || !Double.isFinite(score.normalizedScore())
                    || score.normalizedScore() < 0
                    || score.normalizedScore() > 1
                    || score.exclusiveEvidenceCount() < 0
                    || score.exclusiveEvidenceCount()
                    > score.score()) {
                invalidResponse();
            }

            double expected =
                    (double) score.score() / score.maxScore();

            if (Math.abs(
                    expected - score.normalizedScore()
            ) > 0.0001) {
                invalidResponse();
            }
        }
    }

    private void invalidResponse() {
        throw new BusinessException(
                BodyProfileErrorCode.AI_INVALID_RESPONSE
        );
    }
}