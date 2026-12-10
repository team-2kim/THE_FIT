package com.theFit.domain.member.model.service;

import com.theFit.domain.member.exception.MemberErrorCode;
import com.theFit.domain.member.model.dao.MemberDao;
import com.theFit.domain.member.model.dto.Member;
import com.theFit.domain.member.model.dto.MemberResponse;
import com.theFit.domain.member.model.dto.SignupRequest;
import com.theFit.domain.member.model.dto.EmailAvailabilityRequest;
import com.theFit.domain.member.model.dto.EmailAvailabilityResponse;
import com.theFit.domain.member.model.dto.LoginRequest;
import com.theFit.domain.member.model.dto.LoginResponse;
import com.theFit.domain.member.model.dto.MemberUpdateRequest;
import com.theFit.domain.member.model.dto.PasswordChangeRequest;
import com.theFit.domain.member.model.dto.WithdrawRequest;

import com.theFit.global.exception.CommonErrorCode;
import com.theFit.global.exception.BusinessException;
import com.theFit.global.security.JwtTokenService;
import com.theFit.global.security.AccessTokenStore;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.junit.jupiter.api.DisplayName;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class MemberServiceImplTest {

    private MemberDao memberDao;
    private PasswordEncoder passwordEncoder;
    private MemberServiceImpl memberService;

    private JwtTokenService jwtTokenService;
    private AccessTokenStore accessTokenStore;

    @BeforeEach
    void setUp() {
        memberDao = mock(MemberDao.class);
        passwordEncoder = new BCryptPasswordEncoder();

        jwtTokenService = mock(JwtTokenService.class);
        accessTokenStore = mock(AccessTokenStore.class);

        memberService = new MemberServiceImpl(
                memberDao,
                passwordEncoder,
                jwtTokenService,
                accessTokenStore
        );
    }

    @Test
    void signupSuccess() {
        SignupRequest request = new SignupRequest(
                "FIT@example.com",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        when(memberDao.insertMember(any(Member.class)))
                .thenAnswer(invocation -> {
                    Member member = invocation.getArgument(0);

                    member.setMemberId(1L);
                    member.setRole("USER");
                    member.setStatus("ACTIVE");

                    when(memberDao.findById(1L))
                            .thenReturn(member);

                    assertNotEquals(
                            request.password(),
                            member.getPassword()
                    );

                    assertTrue(passwordEncoder.matches(
                            request.password(),
                            member.getPassword()
                    ));

                    return 1;
                });

        MemberResponse response = memberService.signup(request);

        assertEquals(1L, response.memberId());
        assertEquals("fit@example.com", response.email());
        assertEquals("테스트회원", response.nickname());
        assertEquals("USER", response.role());
        assertEquals("ACTIVE", response.status());
    }

    @Test
    void duplicateEmail() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        when(memberDao.findByEmail(request.email()))
                .thenReturn(new Member());

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.signup(request)
        );

        assertEquals(
                MemberErrorCode.DUPLICATE_EMAIL,
                exception.getErrorCode()
        );

        verify(memberDao, never())
                .insertMember(any(Member.class));
    }

    @Test
    void duplicateEmailDuringInsert() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        when(memberDao.insertMember(any(Member.class)))
                .thenThrow(new DuplicateKeyException(
                        "Duplicate entry for key 'members.email'"
                ));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.signup(request)
        );

        assertEquals(
                MemberErrorCode.DUPLICATE_EMAIL,
                exception.getErrorCode()
        );
    }

    @Test
    void unrelatedIntegrityErrorIsNotDuplicateEmail() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        when(memberDao.insertMember(any(Member.class)))
                .thenThrow(new DuplicateKeyException(
                        "Duplicate entry for key 'members.PRIMARY'"
                ));

        assertThrows(
                DuplicateKeyException.class,
                () -> memberService.signup(request)
        );
    }

    @Test
    @DisplayName("미가입 이메일은 사용 가능")
    void availableEmail() {

        EmailAvailabilityRequest request =
                new EmailAvailabilityRequest("fit@example.com");

        when(memberDao.findByEmail(request.email()))
                .thenReturn(null);

        EmailAvailabilityResponse response =
                memberService.checkEmailAvailability(request);

        assertTrue(response.available());
    }

    @Test
    @DisplayName("이미 가입된 이메일은 사용 불가")
    void registeredEmail() {

        EmailAvailabilityRequest request =
                new EmailAvailabilityRequest("fit@example.com");

        Member member = new Member();
        member.setStatus("ACTIVE");

        when(memberDao.findByEmail(request.email()))
                .thenReturn(member);

        EmailAvailabilityResponse response =
                memberService.checkEmailAvailability(request);

        assertFalse(response.available());
    }

    @Test
    @DisplayName("탈퇴한 회원의 이메일도 사용 불가")
    void withdrawnMemberEmail() {

        EmailAvailabilityRequest request =
                new EmailAvailabilityRequest("fit@example.com");

        Member member = new Member();
        member.setStatus("WITHDRAWN");

        when(memberDao.findByEmail(request.email()))
                .thenReturn(member);

        EmailAvailabilityResponse response =
                memberService.checkEmailAvailability(request);

        assertFalse(response.available());
    }

    @Test
    @DisplayName("DB 조회 오류 발생 시 예외 전달")
    void emailAvailabilityDatabaseError() {

        EmailAvailabilityRequest request =
                new EmailAvailabilityRequest("fit@example.com");

        when(memberDao.findByEmail(request.email()))
                .thenThrow(new IllegalStateException("DB 조회 오류"));

        assertThrows(
                IllegalStateException.class,
                () -> memberService.checkEmailAvailability(request)
        );
    }

    @Test
    @DisplayName("정상 로그인 성공")
    void loginSuccess() {
        Member member = createLoginMember("ACTIVE");

        when(memberDao.findByEmail("test@example.com"))
                .thenReturn(member);

        Jwt token = createLoginToken();

        when(jwtTokenService.issueAccessToken(34L))
                .thenReturn(token);

        when(jwtTokenService.getExpiresIn())
                .thenReturn(1800L);

        LoginResponse response = memberService.login(
                new LoginRequest(
                        "test@example.com", "password123"
                )
        );

        assertEquals("test-access-token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(1800L, response.expiresIn());
        assertEquals(34L, response.member().memberId());

        verify(accessTokenStore).save(
                token.getId(),
                34L,
                token.getExpiresAt()
        );
    }

    @Test
    @DisplayName("존재하지 않는 이메일 로그인 실패")
    void loginWithUnknownEmail() {
        when(memberDao.findByEmail("test@example.com"))
                .thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.login(
                        new LoginRequest(
                                "test@example.com",
                                "password123"
                        )
                )
        );

        assertEquals(
                MemberErrorCode.INVALID_CREDENTIALS,
                exception.getErrorCode()
        );

        verifyNoInteractions(jwtTokenService, accessTokenStore);
    }

    @Test
    @DisplayName("잘못된 비밀번호 로그인 실패")
    void loginWithWrongPassword() {
        Member member = createLoginMember("ACTIVE");

        when(memberDao.findByEmail("test@example.com"))
                .thenReturn(member);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.login(
                        new LoginRequest(
                                "test@example.com",
                                "wrongPassword"
                        )
                )
        );

        assertEquals(
                MemberErrorCode.INVALID_CREDENTIALS,
                exception.getErrorCode()
        );

        verifyNoInteractions(jwtTokenService, accessTokenStore);
    }

    @Test
    @DisplayName("탈퇴 회원 로그인 실패")
    void loginWithWithdrawnMember() {
        Member member = createLoginMember("WITHDRAWN");

        when(memberDao.findByEmail("test@example.com"))
                .thenReturn(member);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.login(
                        new LoginRequest(
                                "test@example.com",
                                "password123"
                        )
                )
        );

        assertEquals(
                MemberErrorCode.INVALID_CREDENTIALS,
                exception.getErrorCode()
        );

        verifyNoInteractions(jwtTokenService, accessTokenStore);
    }

    @Test
    @DisplayName("Redis 토큰 등록 실패 시 로그인 실패")
    void loginWithRedisFailure() {
        Member member = createLoginMember("ACTIVE");
        Jwt token = createLoginToken();

        when(memberDao.findByEmail("test@example.com"))
                .thenReturn(member);

        when(jwtTokenService.issueAccessToken(34L))
                .thenReturn(token);

        doThrow(new IllegalStateException("Redis unavailable"))
                .when(accessTokenStore)
                .save(
                        token.getId(),
                        34L,
                        token.getExpiresAt()
                );

        assertThrows(
                IllegalStateException.class,
                () -> memberService.login(
                        new LoginRequest(
                                "test@example.com",
                                "password123"
                        )
                )
        );
    }

    // 로그인 테스트용 회원 객체
    private Member createLoginMember(String status) {
        Member member = new Member();

        member.setMemberId(34L);
        member.setEmail("test@example.com");
        member.setPassword(
                passwordEncoder.encode("password123")
        );
        member.setNickname("테스트회원");
        member.setName("홍길동");
        member.setRole("USER");
        member.setStatus(status);

        return member;
    }

    // 로그인 테스트용 JWT 객체
    private Jwt createLoginToken() {
        Instant now = Instant.now();

        return Jwt.withTokenValue("test-access-token")
                .header("alg", "HS256")
                .subject("34")
                .claim("jti", "test-token-id")
                .issuer("the-fit")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(1800))
                .build();
    }

    @Test
    @DisplayName("로그아웃 성공 - Redis 활성 토큰 삭제")
    void logoutSuccess() {

        String tokenId = "test-token-id";

        memberService.logout(tokenId);

        verify(accessTokenStore).delete(tokenId);
    }

    @Test
    @DisplayName("Redis 장애 발생 시 로그아웃 실패")
    void logoutWithRedisFailure() {

        String tokenId = "test-token-id";

        doThrow(new IllegalStateException("Redis unavailable"))
                .when(accessTokenStore)
                .delete(tokenId);

        assertThrows(
                IllegalStateException.class,
                () -> memberService.logout(tokenId)
        );
    }

    @Test
    @DisplayName("본인 회원정보 조회 성공")
    void getMyInfoSuccess() {

        Member member = createLoginMember("ACTIVE");

        when(memberDao.findById(34L))
                .thenReturn(member);

        MemberResponse response =
                memberService.getMyInfo(34L);

        assertEquals(34L, response.memberId());
        assertEquals("test@example.com", response.email());
    }

    @Test
    @DisplayName("존재하지 않는 회원 조회 실패")
    void getMyInfoWithUnknownMember() {

        when(memberDao.findById(34L))
                .thenReturn(null);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.getMyInfo(34L)
        );

        assertEquals(
                CommonErrorCode.UNAUTHORIZED,
                exception.getErrorCode()
        );
    }

    @Test
    @DisplayName("탈퇴 회원정보 조회 실패")
    void getMyInfoWithWithdrawnMember() {

        when(memberDao.findById(34L))
                .thenReturn(createLoginMember("WITHDRAWN"));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.getMyInfo(34L)
        );

        assertEquals(
                CommonErrorCode.UNAUTHORIZED,
                exception.getErrorCode()
        );
    }

    @Test
    @DisplayName("회원정보 부분 수정 성공")
    void updateMyInfoSuccess() {

        Member member = createLoginMember("ACTIVE");

        when(memberDao.findById(34L))
                .thenReturn(member);

        when(memberDao.updateMember(member))
                .thenReturn(1);

        MemberResponse response = memberService.updateMyInfo(
                34L,
                new MemberUpdateRequest(
                        "새닉네임", null, null
                )
        );

        assertEquals("새닉네임", response.nickname());
        assertEquals("홍길동", response.name());
        assertEquals("test@example.com", response.email());

        verify(memberDao).updateMember(member);
    }

    @Test
    @DisplayName("비밀번호 변경 및 현재 토큰 무효화 성공")
    void changePasswordSuccess() {

        Member member = createLoginMember("ACTIVE");

        when(memberDao.findById(34L))
                .thenReturn(member);

        when(memberDao.updatePassword(
                eq(34L), eq(member.getPassword()), anyString()
        )).thenReturn(1);

        memberService.changePassword(
                34L,
                new PasswordChangeRequest(
                        "password123",
                        "newPassword123!"
                ),
                "test-token-id"
        );

        verify(memberDao).updatePassword(
                eq(34L),
                eq(member.getPassword()),
                argThat(encoded -> passwordEncoder.matches(
                        "newPassword123!", encoded
                ))
        );

        verify(accessTokenStore).delete("test-token-id");
    }

    @Test
    @DisplayName("현재 비밀번호 불일치 시 변경 실패")
    void changePasswordWithWrongPassword() {

        when(memberDao.findById(34L))
                .thenReturn(createLoginMember("ACTIVE"));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.changePassword(
                        34L,
                        new PasswordChangeRequest(
                                "wrongPassword",
                                "newPassword123!"
                        ),
                        "test-token-id"
                )
        );

        assertEquals(
                MemberErrorCode.INVALID_PASSWORD,
                exception.getErrorCode()
        );

        verify(memberDao, never()).updatePassword(
                anyLong(), anyString(), anyString()
        );

        verifyNoInteractions(accessTokenStore);
    }

    @Test
    @DisplayName("동일 비밀번호로 변경 실패")
    void changePasswordWithSamePassword() {

        when(memberDao.findById(34L))
                .thenReturn(createLoginMember("ACTIVE"));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.changePassword(
                        34L,
                        new PasswordChangeRequest(
                                "password123",
                                "password123"
                        ),
                        "test-token-id"
                )
        );

        assertEquals(
                MemberErrorCode.SAME_PASSWORD,
                exception.getErrorCode()
        );
    }

    @Test
    @DisplayName("회원 탈퇴 성공")
    void withdrawSuccess() {

        Member member = createLoginMember("ACTIVE");

        when(memberDao.findById(34L))
                .thenReturn(member);

        when(memberDao.withdrawMember(
                34L, member.getPassword()
        )).thenReturn(1);

        memberService.withdraw(
                34L,
                new WithdrawRequest("password123"),
                "test-token-id"
        );

        verify(memberDao).withdrawMember(
                34L, member.getPassword()
        );

        verify(accessTokenStore).delete("test-token-id");
    }

    @Test
    @DisplayName("잘못된 비밀번호로 회원 탈퇴 실패")
    void withdrawWithWrongPassword() {

        when(memberDao.findById(34L))
                .thenReturn(createLoginMember("ACTIVE"));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> memberService.withdraw(
                        34L,
                        new WithdrawRequest("wrongPassword"),
                        "test-token-id"
                )
        );

        assertEquals(
                MemberErrorCode.INVALID_PASSWORD,
                exception.getErrorCode()
        );

        verify(memberDao, never()).withdrawMember(
                anyLong(), anyString()
        );

        verifyNoInteractions(accessTokenStore);
    }
}