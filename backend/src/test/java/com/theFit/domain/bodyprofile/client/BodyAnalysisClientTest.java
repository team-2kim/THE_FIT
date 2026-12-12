package com.theFit.domain.bodyprofile.client;

import com.theFit.domain.bodyprofile.exception.BodyProfileErrorCode;
import com.theFit.domain.bodyprofile.model.dto.*;
import com.theFit.global.exception.BusinessException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class BodyAnalysisClientTest {

    private MockRestServiceServer server;
    private BodyAnalysisClient client;

    private static final String REQUEST_ID =
            "a1b2c3d4-1111-4111-8111-123456789abc";

    private static final String URL =
            "http://localhost:8000/internal/v1/body-analyses";

    @BeforeEach
    void setUp() {

        RestClient.Builder builder = RestClient.builder()
                .baseUrl("http://localhost:8000")
                .defaultHeader(
                        "Authorization",
                        "Bearer test-service-token"
                );

        server = MockRestServiceServer
                .bindTo(builder)
                .build();

        client = new BodyAnalysisClient(builder.build());
    }

    @Test
    @DisplayName("정상 AI 분석 요청 및 응답 변환")
    void analyzeSuccess() {

        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(
                        "Authorization",
                        "Bearer test-service-token"
                ))
                .andRespond(withSuccess(
                        validResponse(),
                        MediaType.APPLICATION_JSON
                ));

        AiBodyAnalysisResponse.Data response =
                client.analyze(createRequest());

        assertEquals("WAVE", response.bodyType());
        assertEquals(REQUEST_ID, response.requestId());

        server.verify();
    }

    @Test
    @DisplayName("AI 요청 ID 불일치 거절")
    void rejectMismatchedRequestId() {

        server.expect(requestTo(URL))
                .andRespond(withSuccess(
                        validResponse().replace(
                                REQUEST_ID,
                                "different-request-id"
                        ),
                        MediaType.APPLICATION_JSON
                ));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> client.analyze(createRequest())
        );

        assertEquals(
                BodyProfileErrorCode.AI_INVALID_RESPONSE,
                exception.getErrorCode()
        );

        server.verify();
    }

    @Test
    @DisplayName("AI 판정 상태와 체형 유형 불일치 거절")
    void rejectInvalidBodyType() {

        server.expect(requestTo(URL))
                .andRespond(withSuccess(
                        validResponse().replace(
                                "\"bodyType\":\"WAVE\"",
                                "\"bodyType\":null"
                        ),
                        MediaType.APPLICATION_JSON
                ));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> client.analyze(createRequest())
        );

        assertEquals(
                BodyProfileErrorCode.AI_INVALID_RESPONSE,
                exception.getErrorCode()
        );

        server.verify();
    }

    @Test
    @DisplayName("AI 서버 인증 실패 처리")
    void rejectAiUnauthorized() {

        server.expect(requestTo(URL))
                .andRespond(withStatus(
                        HttpStatus.UNAUTHORIZED
                ));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> client.analyze(createRequest())
        );

        assertEquals(
                BodyProfileErrorCode.AI_SERVER_ERROR,
                exception.getErrorCode()
        );

        server.verify();
    }

    @Test
    @DisplayName("AI 서버 내부 오류 처리")
    void handleAiServerError() {

        server.expect(requestTo(URL))
                .andRespond(withServerError());

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> client.analyze(createRequest())
        );

        assertEquals(
                BodyProfileErrorCode.AI_SERVER_ERROR,
                exception.getErrorCode()
        );

        server.verify();
    }

    private AiBodyAnalysisRequest createRequest() {

        JsonMapper mapper = JsonMapper.builder().build();

        return new AiBodyAnalysisRequest(
                REQUEST_ID,
                1,
                mapper.readTree("""
                        {
                          "Q1":"THIN",
                          "Q2":"SLOPED",
                          "Q3":"UNKNOWN",
                          "Q4":"UNKNOWN",
                          "Q5":"THIN_FLAT",
                          "Q6":"UNKNOWN",
                          "Q7":"UNKNOWN"
                        }
                        """)
        );
    }

    private String validResponse() {

        return """
                {
                  "success":true,
                  "data":{
                    "requestId":"%s",
                    "surveyVersion":1,
                    "classificationVersion":"BODY_RULE_V1",
                    "classificationStatus":"DETERMINED",
                    "bodyType":"WAVE",
                    "bodyTags":[
                      "THIN_CHEST",
                      "SLOPED_SHOULDERS",
                      "THIN_FLAT_HANDS"
                    ],
                    "typeScores":{
                      "STRAIGHT":{
                        "score":0,
                        "maxScore":6,
                        "normalizedScore":0.0,
                        "exclusiveEvidenceCount":0
                      },
                      "WAVE":{
                        "score":3,
                        "maxScore":6,
                        "normalizedScore":0.5,
                        "exclusiveEvidenceCount":2
                      },
                      "NATURAL":{
                        "score":1,
                        "maxScore":3,
                        "normalizedScore":0.3333,
                        "exclusiveEvidenceCount":0
                      }
                    },
                    "analysisText":"웨이브 체형 분석 설명",
                    "holdReason":null,
                    "explanationSource":"GEMINI",
                    "fallbackReason":null
                  }
                }
                """.formatted(REQUEST_ID);
    }

    @Test
    void acceptsFractionalV2ScoresAndTieCandidates() {
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"success":true,"data":{
                    "requestId":"%s","surveyVersion":2,"classificationVersion":"BODY_RULE_V2",
                    "classificationStatus":"UNDETERMINED","bodyType":null,
                    "recommendedBodyType":null,"candidateBodyTypes":["STRAIGHT","WAVE"],
                    "bodyTags":[],"analysisText":"Tied score",
                    "holdReason":"TIED_SCORE","explanationSource":"TEMPLATE",
                    "fallbackReason":"ANALYSIS_UNDETERMINED",
                    "typeScores":{
                        "STRAIGHT":{"score":5.5,"maxScore":11,"normalizedScore":0.5,"exclusiveEvidenceCount":4},
                        "WAVE":{"score":4.5,"maxScore":9,"normalizedScore":0.5,"exclusiveEvidenceCount":2},
                        "NATURAL":{"score":1.0,"maxScore":7,"normalizedScore":0.1429,"exclusiveEvidenceCount":0}
                    }
                }}
                """.formatted(REQUEST_ID), MediaType.APPLICATION_JSON));

        AiBodyAnalysisResponse.Data response = client.analyze(
                new AiBodyAnalysisRequest(REQUEST_ID, 2, createRequest().surveyAnswers())
        );

        assertEquals(5.5, response.typeScores().get("STRAIGHT").score().doubleValue());
        assertEquals(java.util.List.of("STRAIGHT", "WAVE"), response.candidateBodyTypes());
        server.verify();
    }
}
