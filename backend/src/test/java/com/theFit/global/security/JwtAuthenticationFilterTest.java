package com.theFit.global.security;

import java.util.Objects;

import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(JwtAuthenticationFilterTest.TestController.class)
class JwtAuthenticationFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockitoBean
    private AccessTokenStore accessTokenStore;

    @MockitoBean
    private MemberDao memberDao;

    private static final Long MEMBER_ID = 34L;

    private static final String TEST_URL =
            "/api/test/authenticated";

    @Test
    @DisplayName("정상 JWT 인증 성공")
    void authenticateSuccess() throws Exception {

        Jwt token = createToken();
        registerActiveToken(token);

        when(memberDao.findById(MEMBER_ID))
                .thenReturn(createMember("ACTIVE", "USER"));

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberId").value(34))
                .andExpect(jsonPath("$.role").value("ROLE_USER"))
                .andExpect(jsonPath("$.tokenId").value(token.getId()));
    }

    @Test
    @DisplayName("Authorization 헤더 누락 시 401")
    void rejectMissingAuthorization() throws Exception {

        mockMvc.perform(get(TEST_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code")
                        .value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("잘못된 Bearer 형식 거절")
    void rejectInvalidBearer() throws Exception {

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Basic invalid-token"
                        ))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("변조된 JWT 거절")
    void rejectTamperedToken() throws Exception {

        Jwt token = createToken();

        String[] parts = token.getTokenValue().split("\\.");

        char first = parts[2].charAt(0);

        parts[2] = (first == 'A' ? "B" : "A")
                + parts[2].substring(1);

        String tampered = String.join(".", parts);

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + tampered
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(accessTokenStore, memberDao);
    }

    @Test
    @DisplayName("만료된 JWT 거절")
    void rejectExpiredToken() throws Exception {

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("the-fit")
                .subject(MEMBER_ID.toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now.minusSeconds(1800))
                .expiresAt(now.minusSeconds(1))
                .build();

        JwsHeader header = JwsHeader
                .with(MacAlgorithm.HS256)
                .build();

        Jwt expiredToken = jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        );

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(expiredToken)
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(accessTokenStore, memberDao);
    }

    @Test
    @DisplayName("Redis 미등록 토큰 거절")
    void rejectUnregisteredToken() throws Exception {

        Jwt token = createToken();

        when(accessTokenStore.isActive(
                token.getId(), MEMBER_ID
        )).thenReturn(false);

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(memberDao);
    }

    @Test
    @DisplayName("Redis 회원 ID 불일치 토큰 거절")
    void rejectDifferentMember() throws Exception {

        Jwt token = jwtTokenService.issueAccessToken(999L);

        when(accessTokenStore.isActive(
                token.getId(), 999L
        )).thenReturn(false);

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(memberDao);
    }

    @Test
    @DisplayName("존재하지 않는 회원 인증 실패")
    void rejectUnknownMember() throws Exception {

        Jwt token = createToken();
        registerActiveToken(token);

        when(memberDao.findById(MEMBER_ID))
                .thenReturn(null);

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("탈퇴 회원 인증 실패")
    void rejectWithdrawnMember() throws Exception {

        Jwt token = createToken();
        registerActiveToken(token);

        when(memberDao.findById(MEMBER_ID))
                .thenReturn(
                        createMember("WITHDRAWN", "USER")
                );

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("관리자 권한 등록 성공")
    void authenticateAdmin() throws Exception {

        Jwt token = createToken();
        registerActiveToken(token);

        when(memberDao.findById(MEMBER_ID))
                .thenReturn(createMember("ACTIVE", "ADMIN"));

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role")
                        .value("ROLE_ADMIN"));
    }

    @Test
    @DisplayName("등록되지 않은 회원 권한 거절")
    void rejectInvalidRole() throws Exception {

        Jwt token = createToken();
        registerActiveToken(token);

        when(memberDao.findById(MEMBER_ID))
                .thenReturn(createMember("ACTIVE", "UNKNOWN"));

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Redis 장애 발생 시 인증 차단")
    void rejectRedisFailure() throws Exception {

        Jwt token = createToken();

        when(accessTokenStore.isActive(
                token.getId(), MEMBER_ID
        )).thenThrow(
                new IllegalStateException("Redis unavailable")
        );

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code")
                        .value("INTERNAL_SERVER_ERROR"));

        verifyNoInteractions(memberDao);
    }

    @Test
    @DisplayName("DB 장애 발생 시 인증 차단")
    void rejectDatabaseFailure() throws Exception {

        Jwt token = createToken();
        registerActiveToken(token);

        when(memberDao.findById(MEMBER_ID))
                .thenThrow(
                        new IllegalStateException("DB unavailable")
                );

        mockMvc.perform(get(TEST_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code")
                        .value("INTERNAL_SERVER_ERROR"));
    }

    // 테스트용 JWT 발급
    private Jwt createToken() {
        return jwtTokenService.issueAccessToken(MEMBER_ID);
    }

    // Redis 활성 토큰 등록 상태 설정
    private void registerActiveToken(Jwt token) {

        when(accessTokenStore.isActive(
                token.getId(), MEMBER_ID
        )).thenReturn(true);
    }

    // 테스트용 회원 생성
    private Member createMember(String status, String role) {

        Member member = new Member();

        member.setMemberId(MEMBER_ID);
        member.setStatus(status);
        member.setRole(role);

        return member;
    }

    // Authorization 헤더 생성
    private String bearer(Jwt token) {
        return "Bearer " + token.getTokenValue();
    }

    // 테스트 환경에서만 사용하는 Controller
    @RestController
    static class TestController {

        @GetMapping("/api/test/authenticated")
        public Map<String, Object> authenticated(
                @AuthenticationPrincipal Long memberId,
                Authentication authentication
        ) {

            return Map.of(
                    "memberId", memberId,
                    "role", Objects.requireNonNull(
                            authentication
                                    .getAuthorities()
                                    .iterator()
                                    .next()
                                    .getAuthority()
                    ),
                    "tokenId", Objects.requireNonNull(
                            authentication.getDetails()
                    )
            );
        }
    }

    @Test
    @DisplayName("정상 JWT로 로그아웃 성공")
    void logoutSuccess() throws Exception {

        Jwt token = createToken();

        registerActiveToken(token);

        when(memberDao.findById(MEMBER_ID))
                .thenReturn(createMember("ACTIVE", "USER"));

        mockMvc.perform(post("/api/auth/logout")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error").doesNotExist());

        verify(accessTokenStore).delete(token.getId());
    }

    @Test
    @DisplayName("토큰 없이 로그아웃 요청 시 401")
    void logoutWithoutToken() throws Exception {

        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code")
                        .value("UNAUTHORIZED"));

        verifyNoInteractions(accessTokenStore);
    }

    @Test
    @DisplayName("이미 무효화된 토큰으로 로그아웃 요청 시 401")
    void logoutWithInvalidatedToken() throws Exception {

        Jwt token = createToken();

        when(accessTokenStore.isActive(
                token.getId(), MEMBER_ID
        )).thenReturn(false);

        mockMvc.perform(post("/api/auth/logout")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isUnauthorized());

        verify(accessTokenStore, never()).delete(anyString());
    }

    @Test
    @DisplayName("Redis 삭제 실패 시 500 응답")
    void logoutWithRedisFailure() throws Exception {

        Jwt token = createToken();

        registerActiveToken(token);

        when(memberDao.findById(MEMBER_ID))
                .thenReturn(createMember("ACTIVE", "USER"));

        doThrow(new IllegalStateException("Redis unavailable"))
                .when(accessTokenStore)
                .delete(token.getId());

        mockMvc.perform(post("/api/auth/logout")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(token)
                        ))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code")
                        .value("INTERNAL_SERVER_ERROR"));
    }
}