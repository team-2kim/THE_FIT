package com.theFit.domain.member.controller;

import com.theFit.domain.member.exception.MemberErrorCode;
import com.theFit.domain.member.model.dto.MemberResponse;
import com.theFit.domain.member.model.dto.SignupRequest;
import com.theFit.domain.member.model.dto.EmailAvailabilityRequest;
import com.theFit.domain.member.model.dto.EmailAvailabilityResponse;
import com.theFit.domain.member.model.service.MemberService;
import com.theFit.domain.member.model.dto.LoginRequest;
import com.theFit.domain.member.model.dto.LoginResponse;

import com.theFit.global.exception.BusinessException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class MemberControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemberService memberService;

    private static final String SIGNUP_URL = "/api/auth/signup";

    private static final String VALID_REQUEST = """
            {
                "email": "fit@example.com",
                "password": "Fit12345!",
                "nickname": "테스트회원"
            }
            """;

    private MemberResponse createResponse() {
        return new MemberResponse(
                1L,
                "fit@example.com",
                "테스트회원",
                null,
                null,
                "USER",
                "ACTIVE"
        );
    }

    private ResultActions signup(String requestBody) throws Exception {
        return mockMvc.perform(
                post(SIGNUP_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody)
        );
    }

    @Test
    @DisplayName("정상 회원가입 시 HTTP 201 및 회원정보 반환")
    void signupSuccess() throws Exception {

        when(memberService.signup(any(SignupRequest.class)))
                .thenReturn(createResponse());

        signup(VALID_REQUEST)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.memberId").value(1))
                .andExpect(jsonPath("$.data.email").value("fit@example.com"))
                .andExpect(jsonPath("$.data.nickname").value("테스트회원"))
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    @DisplayName("필수 입력값 누락 시 HTTP 400 반환")
    void missingRequiredFields() throws Exception {

        signup("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.data").doesNotExist());

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("잘못된 이메일 형식 거절")
    void invalidEmail() throws Exception {

        signup(VALID_REQUEST.replace(
                "fit@example.com", "invalid-email"
        ))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("8자 미만의 비밀번호 거절")
    void shortPassword() throws Exception {

        signup(VALID_REQUEST.replace("Fit12345!", "1234"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("20자를 초과한 닉네임 거절")
    void longNickname() throws Exception {

        signup(VALID_REQUEST.replace(
                "테스트회원", "가".repeat(21)
        ))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("잘못된 JSON 요청 시 HTTP 400 반환")
    void invalidJson() throws Exception {

        signup("{")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("중복 이메일 가입 시 HTTP 409 반환")
    void duplicateEmail() throws Exception {

        when(memberService.signup(any(SignupRequest.class)))
                .thenThrow(new BusinessException(
                        MemberErrorCode.DUPLICATE_EMAIL
                ));

        signup(VALID_REQUEST)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_EMAIL"))
                .andExpect(jsonPath("$.error.message")
                        .value("이미 가입된 이메일입니다."))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @DisplayName("예상하지 못한 서버 오류 발생 시 HTTP 500 반환")
    void internalServerError() throws Exception {

        when(memberService.signup(any(SignupRequest.class)))
                .thenThrow(new RuntimeException("테스트 서버 오류"));

        signup(VALID_REQUEST)
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code")
                        .value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.error.message")
                        .value("서버 내부 오류가 발생했습니다."));
    }

    @Test
    @DisplayName("이메일 정규화 후 Service에 전달")
    void normalizeEmail() throws Exception {

        when(memberService.signup(any(SignupRequest.class)))
                .thenReturn(createResponse());

        signup(VALID_REQUEST.replace(
                "fit@example.com", "  FIT@example.com  "
        ))
                .andExpect(status().isCreated());

        verify(memberService).signup(
                argThat(request ->
                        "fit@example.com".equals(request.email())
                )
        );
    }

    @Test
    @DisplayName("회원가입 응답에 비밀번호가 포함되지 않음")
    void passwordNotExposed() throws Exception {

        when(memberService.signup(any(SignupRequest.class)))
                .thenReturn(createResponse());

        signup(VALID_REQUEST)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    private static final String EMAIL_AVAILABILITY_URL =
            "/api/auth/email-availability";

    @Test
    @DisplayName("미가입 이메일 조회 시 HTTP 200 및 true 반환")
    void availableEmail() throws Exception {

        when(memberService.checkEmailAvailability(
                any(EmailAvailabilityRequest.class)))
                .thenReturn(new EmailAvailabilityResponse(true));

        mockMvc.perform(get(EMAIL_AVAILABILITY_URL)
                        .param("email", "fit@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.available").value(true))
                .andExpect(jsonPath("$.data.memberId").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.email").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.password").doesNotHaveJsonPath());
    }

    @Test
    @DisplayName("가입된 이메일 조회 시 HTTP 200 및 false 반환")
    void registeredEmail() throws Exception {

        when(memberService.checkEmailAvailability(
                any(EmailAvailabilityRequest.class)))
                .thenReturn(new EmailAvailabilityResponse(false));

        mockMvc.perform(get(EMAIL_AVAILABILITY_URL)
                        .param("email", "fit@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.available").value(false));
    }

    @Test
    @DisplayName("이메일 파라미터 누락 시 HTTP 400 반환")
    void missingEmailParameter() throws Exception {

        mockMvc.perform(get(EMAIL_AVAILABILITY_URL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("빈 이메일 입력 시 HTTP 400 반환")
    void emptyEmailParameter() throws Exception {

        mockMvc.perform(get(EMAIL_AVAILABILITY_URL)
                        .param("email", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("잘못된 이메일 형식 조회 시 HTTP 400 반환")
    void invalidEmailAvailability() throws Exception {

        mockMvc.perform(get(EMAIL_AVAILABILITY_URL)
                        .param("email", "invalid-email"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("최대 길이를 초과한 이메일 조회 거절")
    void longEmailAvailability() throws Exception {

        mockMvc.perform(get(EMAIL_AVAILABILITY_URL)
                        .param("email",
                                "a".repeat(256) + "@example.com"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("정규화한 이메일을 Service에 전달")
    void normalizeAvailabilityEmail() throws Exception {

        when(memberService.checkEmailAvailability(
                any(EmailAvailabilityRequest.class)))
                .thenReturn(new EmailAvailabilityResponse(true));

        mockMvc.perform(get(EMAIL_AVAILABILITY_URL)
                        .param("email", "  FIT@example.com  "))
                .andExpect(status().isOk());

        verify(memberService).checkEmailAvailability(
                argThat(request ->
                        "fit@example.com".equals(request.email())
                )
        );
    }

    @Test
    @DisplayName("이메일 조회 중 서버 오류 발생 시 HTTP 500 반환")
    void emailAvailabilityServerError() throws Exception {

        when(memberService.checkEmailAvailability(
                any(EmailAvailabilityRequest.class)))
                .thenThrow(new RuntimeException("DB 조회 오류"));

        mockMvc.perform(get(EMAIL_AVAILABILITY_URL)
                        .param("email", "fit@example.com"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code")
                        .value("INTERNAL_SERVER_ERROR"));
    }

    @Test
    @DisplayName("로그인 API 성공 - 200 OK")
    void loginSuccess() throws Exception {

        MemberResponse member = new MemberResponse(
                34L,
                "test@example.com",
                "테스트회원",
                "홍길동",
                null,
                "USER",
                "ACTIVE"
        );

        LoginResponse response = new LoginResponse(
                "test-access-token",
                "Bearer",
                1800L,
                member
        );

        when(memberService.login(any(LoginRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "email": "test@example.com",
                                "password": "password123"
                            }
                            """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken")
                        .value("test-access-token"))
                .andExpect(jsonPath("$.data.tokenType")
                        .value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn")
                        .value(1800))
                .andExpect(jsonPath("$.data.member.memberId")
                        .value(34))
                .andExpect(jsonPath("$.data.member.password")
                        .doesNotExist());
    }

    @Test
    @DisplayName("로그인 인증 실패 - 401 Unauthorized")
    void loginFailure() throws Exception {

        when(memberService.login(any(LoginRequest.class)))
                .thenThrow(new BusinessException(
                        MemberErrorCode.INVALID_CREDENTIALS
                ));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "email": "test@example.com",
                                "password": "wrongPassword"
                            }
                            """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code")
                        .value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("잘못된 이메일 형식 - 400 Bad Request")
    void loginWithInvalidEmail() throws Exception {

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "email": "invalid-email",
                                "password": "password123"
                            }
                            """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code")
                        .value("INVALID_INPUT"));

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("비밀번호 누락 - 400 Bad Request")
    void loginWithoutPassword() throws Exception {

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "email": "test@example.com"
                            }
                            """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code")
                        .value("INVALID_INPUT"));

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("서버 내부 오류 - 500 Internal Server Error")
    void loginWithServerError() throws Exception {

        when(memberService.login(any(LoginRequest.class)))
                .thenThrow(
                        new IllegalStateException("Redis unavailable")
                );

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "email": "test@example.com",
                                "password": "password123"
                            }
                            """))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code")
                        .value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }
}