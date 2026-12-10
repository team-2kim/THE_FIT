package com.theFit.domain.bodyprofile.controller;

import com.theFit.domain.bodyprofile.model.dto.*;
import com.theFit.domain.bodyprofile.model.service.BodyProfileService;
import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;
import com.theFit.domain.bodyprofile.model.service.BodyAnalysisService;
import com.theFit.domain.bodyprofile.exception.BodyProfileErrorCode;

import com.theFit.global.exception.BusinessException;
import com.theFit.global.exception.CommonErrorCode;
import com.theFit.global.security.AccessTokenStore;
import com.theFit.global.security.JwtTokenService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.json.JsonMapper;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class BodyProfileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private BodyProfileService bodyProfileService;

    @MockitoBean
    private MemberDao memberDao;

    @MockitoBean
    private AccessTokenStore accessTokenStore;

    @MockitoBean
    private BodyAnalysisService bodyAnalysisService;

    private static final String URL =
            "/api/members/me/body-profile";

    private static final String VALID_REQUEST = """
            {
              "surveyVersion": 1,
              "surveyAnswers": {
                "Q1": "THIN",
                "Q2": "SLOPED",
                "Q3": "UNKNOWN",
                "Q4": "UNKNOWN",
                "Q5": "THIN_FLAT",
                "Q6": "UNKNOWN",
                "Q7": "UNKNOWN"
              }
            }
            """;

    @Test
    @DisplayName("체형 프로필 조회 성공")
    void getBodyProfileSuccess() throws Exception {

        Jwt jwt = createToken();

        when(bodyProfileService.getBodyProfile(34L))
                .thenReturn(createResponse());

        mockMvc.perform(get(URL)
                        .header("Authorization", bearer(jwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.memberId").value(34))
                .andExpect(jsonPath("$.data.analysisStatus")
                        .value("PENDING"));

        verify(bodyProfileService).getBodyProfile(34L);
    }

    @Test
    @DisplayName("체형 프로필 미등록 시 HTTP 404 반환")
    void profileNotFound() throws Exception {

        Jwt jwt = createToken();

        when(bodyProfileService.getBodyProfile(34L))
                .thenThrow(new BusinessException(
                        CommonErrorCode.NOT_FOUND
                ));

        mockMvc.perform(get(URL)
                        .header("Authorization", bearer(jwt)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code")
                        .value("NOT_FOUND"));
    }

    @Test
    @DisplayName("체형 설문 저장 성공")
    void saveBodyProfileSuccess() throws Exception {

        Jwt jwt = createToken();

        when(bodyProfileService.saveBodyProfile(
                eq(34L), any(BodyProfileRequest.class)
        )).thenReturn(createResponse());

        mockMvc.perform(put(URL)
                        .header("Authorization", bearer(jwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.analysisStatus")
                        .value("PENDING"))
                .andExpect(jsonPath("$.data.surveyAnswers.Q1")
                        .value("THIN"));

        verify(bodyProfileService).saveBodyProfile(
                eq(34L), any(BodyProfileRequest.class)
        );
    }

    @Test
    @DisplayName("잘못된 설문 응답 코드 거절")
    void invalidSurveyAnswer() throws Exception {

        Jwt jwt = createToken();

        mockMvc.perform(put(URL)
                        .header("Authorization", bearer(jwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST.replace(
                                "THIN", "INVALID"
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code")
                        .value("INVALID_INPUT"));

        verifyNoInteractions(bodyProfileService);
    }

    @Test
    @DisplayName("미인증 사용자 접근 거절")
    void rejectUnauthenticatedRequests() throws Exception {

        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(bodyProfileService);
    }

    @Test
    @DisplayName("다른 회원 ID 전달 시에도 본인 프로필만 조회")
    void ignoreRequestedMemberId() throws Exception {

        Jwt jwt = createToken();

        when(bodyProfileService.getBodyProfile(34L))
                .thenReturn(createResponse());

        mockMvc.perform(get(URL)
                        .param("memberId", "999")
                        .header("Authorization", bearer(jwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memberId").value(34));

        verify(bodyProfileService).getBodyProfile(34L);

        verify(bodyProfileService, never())
                .getBodyProfile(999L);
    }

    private Jwt createToken() {

        Jwt jwt =
                jwtTokenService.issueAccessToken(34L);

        Member member = new Member();

        member.setMemberId(34L);
        member.setRole("USER");
        member.setStatus("ACTIVE");

        when(memberDao.findById(34L))
                .thenReturn(member);

        when(accessTokenStore.isActive(
                jwt.getId(), 34L
        )).thenReturn(true);

        return jwt;
    }

    private BodyProfileResponse createResponse() {

        BodyProfile profile = new BodyProfile();

        profile.setMemberId(34L);
        profile.setSurveyVersion(1);
        profile.setAnalysisStatus("PENDING");

        profile.setSurveyAnswers(
                jsonMapper.readTree(VALID_REQUEST)
                        .get("surveyAnswers")
                        .toString()
        );

        return BodyProfileResponse.from(
                profile, jsonMapper
        );
    }

    private String bearer(Jwt jwt) {
        return "Bearer " + jwt.getTokenValue();
    }

    @Test
    @DisplayName("AI 체형 분석 요청 성공")
    void analyzeSuccess() throws Exception {

        Jwt jwt = createToken();

        BodyProfile profile = new BodyProfile();

        profile.setMemberId(34L);
        profile.setSurveyVersion(1);
        profile.setSurveyAnswers(
                jsonMapper.readTree(VALID_REQUEST)
                        .get("surveyAnswers")
                        .toString()
        );

        profile.setBodyType("WAVE");
        profile.setAnalysisStatus("COMPLETED");
        profile.setClassificationVersion("BODY_RULE_V1");

        when(bodyAnalysisService.analyze(34L))
                .thenReturn(
                        BodyProfileResponse.from(
                                profile, jsonMapper
                        )
                );

        mockMvc.perform(post(URL + "/analysis")
                        .header(
                                "Authorization",
                                bearer(jwt)
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success")
                        .value(true))
                .andExpect(jsonPath("$.data.bodyType")
                        .value("WAVE"))
                .andExpect(jsonPath("$.data.analysisStatus")
                        .value("COMPLETED"));

        verify(bodyAnalysisService).analyze(34L);
    }

    @Test
    @DisplayName("미인증 AI 분석 요청 거절")
    void analyzeWithoutAuthentication() throws Exception {

        mockMvc.perform(post(URL + "/analysis"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(bodyAnalysisService);
    }

    @Test
    @DisplayName("AI 서버 연결 실패 시 HTTP 503 반환")
    void analyzeWithAiServerFailure() throws Exception {

        Jwt jwt = createToken();

        when(bodyAnalysisService.analyze(34L))
                .thenThrow(new BusinessException(
                        BodyProfileErrorCode.AI_SERVER_UNAVAILABLE
                ));

        mockMvc.perform(post(URL + "/analysis")
                        .header(
                                "Authorization",
                                bearer(jwt)
                        ))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code")
                        .value("AI_SERVER_UNAVAILABLE"));
    }
}