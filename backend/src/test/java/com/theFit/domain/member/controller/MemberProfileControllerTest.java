package com.theFit.domain.member.controller;

import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.*;
import com.theFit.domain.member.model.service.MemberService;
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

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class MemberProfileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private MemberService memberService;

    @MockitoBean
    private MemberDao memberDao;

    @MockitoBean
    private AccessTokenStore accessTokenStore;

    private static final String URL = "/api/members/me";

    @Test
    @DisplayName("인증된 본인 정보 조회 성공")
    void getMyInfoSuccess() throws Exception {

        Jwt jwt = createToken();

        when(memberService.getMyInfo(34L))
                .thenReturn(createResponse());

        mockMvc.perform(get(URL)
                        .param("memberId", "999")
                        .header("Authorization", bearer(jwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.memberId").value(34))
                .andExpect(jsonPath("$.data.password")
                        .doesNotExist());

        verify(memberService).getMyInfo(34L);
    }

    @Test
    @DisplayName("회원정보 수정 성공")
    void updateMyInfoSuccess() throws Exception {

        Jwt jwt = createToken();

        when(memberService.updateMyInfo(
                eq(34L), any(MemberUpdateRequest.class)
        )).thenReturn(createResponse());

        mockMvc.perform(patch(URL)
                        .header("Authorization", bearer(jwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"새닉네임"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(memberService).updateMyInfo(
                34L,
                new MemberUpdateRequest(
                        "새닉네임", null, null
                )
        );
    }

    @Test
    @DisplayName("공백 닉네임 수정 거절")
    void updateWithBlankNickname() throws Exception {

        Jwt jwt = createToken();

        mockMvc.perform(patch(URL)
                        .header("Authorization", bearer(jwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"   "}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("비밀번호 변경 성공")
    void changePasswordSuccess() throws Exception {

        Jwt jwt = createToken();

        mockMvc.perform(patch(URL + "/password")
                        .header("Authorization", bearer(jwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "currentPassword":"password123",
                                    "newPassword":"newPassword123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(memberService).changePassword(
                eq(34L),
                any(PasswordChangeRequest.class),
                eq(jwt.getId())
        );
    }

    @Test
    @DisplayName("8자 미만 새 비밀번호 거절")
    void changeWithShortPassword() throws Exception {

        Jwt jwt = createToken();

        mockMvc.perform(patch(URL + "/password")
                        .header("Authorization", bearer(jwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "currentPassword":"password123",
                                    "newPassword":"1234"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("회원 탈퇴 성공")
    void withdrawSuccess() throws Exception {

        Jwt jwt = createToken();

        mockMvc.perform(delete(URL)
                        .header("Authorization", bearer(jwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password":"password123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(memberService).withdraw(
                eq(34L),
                any(WithdrawRequest.class),
                eq(jwt.getId())
        );
    }

    @Test
    @DisplayName("비밀번호 없이 탈퇴 요청 거절")
    void withdrawWithoutPassword() throws Exception {

        Jwt jwt = createToken();

        mockMvc.perform(delete(URL)
                        .header("Authorization", bearer(jwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("미인증 회원정보 관리 API 접근 차단")
    void rejectUnauthenticatedRequests() throws Exception {

        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch(URL))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch(URL + "/password"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete(URL))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(memberService);
    }

    private Jwt createToken() {

        Jwt jwt = jwtTokenService.issueAccessToken(34L);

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

    private MemberResponse createResponse() {
        return new MemberResponse(
                34L,
                "test@example.com",
                "새닉네임",
                null,
                null,
                "USER",
                "ACTIVE"
        );
    }

    private String bearer(Jwt jwt) {
        return "Bearer " + jwt.getTokenValue();
    }
}