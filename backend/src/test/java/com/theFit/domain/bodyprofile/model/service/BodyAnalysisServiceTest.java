package com.theFit.domain.bodyprofile.model.service;

import com.theFit.domain.bodyprofile.client.BodyAnalysisClient;
import com.theFit.domain.bodyprofile.exception.BodyProfileErrorCode;
import com.theFit.domain.bodyprofile.model.dao.BodyProfileDao;
import com.theFit.domain.bodyprofile.model.dto.*;

import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BodyAnalysisServiceTest {

    private BodyProfileDao bodyProfileDao;
    private BodyAnalysisClient bodyAnalysisClient;
    private BodyAnalysisService service;
    private JsonMapper jsonMapper;
    private BodyProfile profile;

    @BeforeEach
    void setUp() {

        bodyProfileDao = mock(BodyProfileDao.class);
        bodyAnalysisClient = mock(BodyAnalysisClient.class);
        jsonMapper = JsonMapper.builder().build();

        service = new BodyAnalysisService(
                bodyProfileDao,
                bodyAnalysisClient,
                jsonMapper
        );

        profile = new BodyProfile();

        profile.setMemberId(34L);
        profile.setSurveyVersion(1);
        profile.setAnalysisStatus("PENDING");

        profile.setSurveyAnswers("""
                {
                  "Q1":"THIN",
                  "Q2":"SLOPED",
                  "Q3":"UNKNOWN",
                  "Q4":"UNKNOWN",
                  "Q5":"THIN_FLAT",
                  "Q6":"UNKNOWN",
                  "Q7":"UNKNOWN"
                }
                """);

        when(bodyProfileDao.findByMemberId(34L))
                .thenReturn(profile);

        when(bodyProfileDao.startAnalysis(
                eq(34L), anyString()
        )).thenAnswer(invocation -> {

            profile.setAnalysisRequestId(
                    invocation.getArgument(1)
            );

            profile.setAnalysisStatus("PROCESSING");

            return 1;
        });

        when(bodyProfileDao.completeAnalysis(
                any(BodyProfile.class)
        )).thenAnswer(invocation -> {

            BodyProfile result = invocation.getArgument(0);

            profile.setBodyType(result.getBodyType());
            profile.setBodyTags(result.getBodyTags());
            profile.setTypeScores(result.getTypeScores());

            profile.setClassificationVersion(
                    result.getClassificationVersion()
            );

            profile.setAnalysisText(
                    result.getAnalysisText()
            );

            profile.setHoldReason(result.getHoldReason());

            profile.setExplanationSource(
                    result.getExplanationSource()
            );

            profile.setFallbackReason(
                    result.getFallbackReason()
            );

            profile.setAnalysisStatus("COMPLETED");

            return 1;
        });
    }

    @Test
    @DisplayName("AI 체형 분석 성공 및 결과 저장")
    void analyzeSuccess() {

        mockAiResponse(false);

        BodyProfileResponse response =
                service.analyze(34L);

        assertEquals("WAVE", response.bodyType());
        assertEquals("COMPLETED", response.analysisStatus());
        assertEquals(
                "DETERMINED",
                response.classificationStatus()
        );

        verify(bodyProfileDao).completeAnalysis(
                any(BodyProfile.class)
        );

        verify(bodyProfileDao, never()).failAnalysis(
                anyLong(), anyString()
        );
    }

    @Test
    @DisplayName("체형 판정 보류도 분석 완료 처리")
    void analyzeUndetermined() {

        mockAiResponse(true);

        BodyProfileResponse response =
                service.analyze(34L);

        assertNull(response.bodyType());

        assertEquals(
                "UNDETERMINED",
                response.classificationStatus()
        );

        assertEquals(
                "COMPLETED",
                response.analysisStatus()
        );

        assertEquals(
                "TEMPLATE",
                response.explanationSource()
        );
    }

    @Test
    @DisplayName("저장된 설문 없이 분석 요청 거절")
    void analyzeWithoutProfile() {

        when(bodyProfileDao.findByMemberId(34L))
                .thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.analyze(34L)
        );

        assertEquals(
                CommonErrorCode.NOT_FOUND,
                exception.getErrorCode()
        );

        verifyNoInteractions(bodyAnalysisClient);
    }

    @Test
    @DisplayName("분석 중 중복 요청 거절")
    void rejectDuplicateAnalysis() {

        when(bodyProfileDao.startAnalysis(
                eq(34L), anyString()
        )).thenReturn(0);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.analyze(34L)
        );

        assertEquals(
                CommonErrorCode.CONFLICT,
                exception.getErrorCode()
        );

        verifyNoInteractions(bodyAnalysisClient);
    }

    @Test
    @DisplayName("AI 서버 장애 시 분석 실패 처리")
    void analyzeWithAiFailure() {

        when(bodyAnalysisClient.analyze(
                any(AiBodyAnalysisRequest.class)
        )).thenThrow(new BusinessException(
                BodyProfileErrorCode.AI_SERVER_UNAVAILABLE
        ));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.analyze(34L)
        );

        assertEquals(
                BodyProfileErrorCode.AI_SERVER_UNAVAILABLE,
                exception.getErrorCode()
        );

        verify(bodyProfileDao).failAnalysis(
                eq(34L), anyString()
        );

        verify(bodyProfileDao, never())
                .completeAnalysis(any());
    }

    @Test
    @DisplayName("설문 변경 이후 도착한 이전 AI 응답 저장 차단")
    void rejectOutdatedAnalysis() {

        mockAiResponse(false);

        when(bodyProfileDao.completeAnalysis(
                any(BodyProfile.class)
        )).thenReturn(0);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.analyze(34L)
        );

        assertEquals(
                CommonErrorCode.CONFLICT,
                exception.getErrorCode()
        );

        verify(bodyProfileDao, never()).failAnalysis(
                anyLong(), anyString()
        );
    }

    private void mockAiResponse(boolean undetermined) {

        when(bodyAnalysisClient.analyze(
                any(AiBodyAnalysisRequest.class)
        )).thenAnswer(invocation -> {

            AiBodyAnalysisRequest request =
                    invocation.getArgument(0);

            return new AiBodyAnalysisResponse.Data(
                    request.requestId(),
                    1,
                    "BODY_RULE_V1",
                    undetermined
                            ? "UNDETERMINED"
                            : "DETERMINED",
                    undetermined ? null : "WAVE",
                    List.of(
                            "THIN_CHEST",
                            "SLOPED_SHOULDERS"
                    ),
                    Map.of(
                            "WAVE",
                            new AiBodyAnalysisResponse.TypeScore(
                                    3, 6, 0.5, 2
                            )
                    ),
                    "체형 분석 설명",
                    undetermined
                            ? "INSUFFICIENT_EXCLUSIVE_EVIDENCE"
                            : null,
                    undetermined ? "TEMPLATE" : "GEMINI",
                    undetermined
                            ? "ANALYSIS_UNDETERMINED"
                            : null,
                    null,
                    null
            );
        });
    }
}