package com.theFit.domain.bodyprofile.model.service;

import com.theFit.domain.bodyprofile.model.dao.BodyProfileDao;
import com.theFit.domain.bodyprofile.model.dto.*;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BodyProfileServiceImplTest {

    private BodyProfileDao bodyProfileDao;
    private BodyProfileServiceImpl bodyProfileService;
    private JsonMapper jsonMapper;

    @BeforeEach
    void setUp() {

        bodyProfileDao =
                mock(BodyProfileDao.class);

        jsonMapper =
                JsonMapper.builder().build();

        bodyProfileService =
                new BodyProfileServiceImpl(
                        bodyProfileDao, jsonMapper
                );
    }

    @Test
    @DisplayName("체형 프로필 조회 성공")
    void getBodyProfileSuccess() {

        when(bodyProfileDao.findByMemberId(34L))
                .thenReturn(createProfile());

        BodyProfileResponse response =
                bodyProfileService.getBodyProfile(34L);

        assertEquals(34L, response.memberId());
        assertEquals(1, response.surveyVersion());
        assertEquals("PENDING", response.analysisStatus());

        assertEquals(
                "THIN",
                response.surveyAnswers().get("Q1").asText()
        );

        assertNull(response.bodyType());
        assertNull(response.classificationStatus());
    }

    @Test
    @DisplayName("저장된 체형 프로필이 없는 경우 조회 실패")
    void bodyProfileNotFound() {

        when(bodyProfileDao.findByMemberId(34L))
                .thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> bodyProfileService.getBodyProfile(34L)
        );

        assertEquals(
                CommonErrorCode.NOT_FOUND,
                exception.getErrorCode()
        );
    }

    @Test
    @DisplayName("체형 설문 저장 성공")
    void saveBodyProfileSuccess() {

        when(bodyProfileDao.upsertBodyProfile(
                any(BodyProfile.class)
        )).thenReturn(1);

        when(bodyProfileDao.findByMemberId(34L))
                .thenReturn(createProfile());

        BodyProfileResponse response =
                bodyProfileService.saveBodyProfile(
                        34L,
                        new BodyProfileRequest(1, validAnswers())
                );

        assertEquals(34L, response.memberId());
        assertEquals("PENDING", response.analysisStatus());

        verify(bodyProfileDao).upsertBodyProfile(
                argThat(profile ->
                        profile.getMemberId().equals(34L)
                                && profile.getSurveyVersion().equals(1)
                                && jsonMapper.readTree(
                                profile.getSurveyAnswers()
                        ).get("Q1").asText().equals("THIN")
                )
        );
    }

    @Test
    @DisplayName("DB 저장 오류 발생 시 예외 전달")
    void saveWithDatabaseFailure() {

        when(bodyProfileDao.upsertBodyProfile(
                any(BodyProfile.class)
        )).thenThrow(
                new IllegalStateException("DB unavailable")
        );

        assertThrows(
                IllegalStateException.class,
                () -> bodyProfileService.saveBodyProfile(
                        34L,
                        new BodyProfileRequest(1, validAnswers())
                )
        );

        verify(bodyProfileDao, never())
                .findByMemberId(anyLong());
    }

    @Test
    @DisplayName("분석 완료 및 체형 판정 성공 상태 변환")
    void determinedProfile() {

        BodyProfile profile = createProfile();

        profile.setAnalysisStatus("COMPLETED");
        profile.setBodyType("WAVE");

        BodyProfileResponse response =
                BodyProfileResponse.from(profile, jsonMapper);

        assertEquals(
                "DETERMINED",
                response.classificationStatus()
        );
    }

    @Test
    @DisplayName("분석 완료 및 체형 판정 보류 상태 변환")
    void undeterminedProfile() {

        BodyProfile profile = createProfile();

        profile.setAnalysisStatus("COMPLETED");
        profile.setBodyType(null);

        BodyProfileResponse response =
                BodyProfileResponse.from(profile, jsonMapper);

        assertEquals(
                "UNDETERMINED",
                response.classificationStatus()
        );
    }

    private BodyProfile createProfile() {

        BodyProfile profile = new BodyProfile();

        profile.setMemberId(34L);
        profile.setSurveyVersion(1);
        profile.setAnalysisStatus("PENDING");

        profile.setSurveyAnswers(
                jsonMapper.writeValueAsString(validAnswers())
        );

        return profile;
    }

    private Map<String, String> validAnswers() {

        return Map.of(
                "Q1", "THIN",
                "Q2", "SLOPED",
                "Q3", "UNKNOWN",
                "Q4", "UNKNOWN",
                "Q5", "THIN_FLAT",
                "Q6", "UNKNOWN",
                "Q7", "UNKNOWN"
        );
    }

    @Test
    void usesSavedSelectionForFittingAndRejectsAnOutsideCandidate() {
        BodyProfile profile = createProfile();
        profile.setSurveyVersion(2);
        profile.setAnalysisStatus("COMPLETED");
        profile.setAnalysisRequestId("current-analysis");
        profile.setHoldReason("TIED_SCORE");
        profile.setTypeScores("""
                {"STRAIGHT":{"score":5.5,"maxScore":11},
                 "WAVE":{"score":4.5,"maxScore":9},
                 "NATURAL":{"score":1,"maxScore":7}}
                """);
        when(bodyProfileDao.findByMemberId(34L)).thenReturn(profile);
        when(bodyProfileDao.updateSelectedFittingType(34L, "current-analysis", "WAVE"))
                .thenAnswer(invocation -> {
                    profile.setBodyType("WAVE");
                    return 1;
                });

        assertThrows(BusinessException.class,
                () -> bodyProfileService.selectFittingType(34L, "NATURAL"));
        BodyProfileResponse response = bodyProfileService.selectFittingType(34L, "WAVE");

        assertEquals("WAVE", response.bodyType());
        assertEquals("UNDETERMINED", response.classificationStatus());
        assertEquals("WAVE", response.selectedFittingType());
        assertEquals("WAVE", bodyProfileService.getBodyProfile(34L).fittingBodyType());
    }
}
