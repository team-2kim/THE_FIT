package com.theFit.domain.bodyprofile.controller;

import com.theFit.domain.bodyprofile.model.dto.*;
import com.theFit.domain.bodyprofile.model.service.BodyProfileService;
import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;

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
}