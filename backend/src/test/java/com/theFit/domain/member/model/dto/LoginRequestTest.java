package com.theFit.domain.member.model.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LoginRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    @DisplayName("정상 로그인 요청 검증 성공")
    void validLoginRequest() {
        LoginRequest request = new LoginRequest(
                "test@example.com", "password123"
        );

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("이메일 정규화")
    void normalizeEmail() {
        LoginRequest request = new LoginRequest(
                "  TEST@EXAMPLE.COM  ", "password123"
        );

        assertEquals("test@example.com", request.email());
    }

    @Test
    @DisplayName("이메일 누락 시 검증 실패")
    void rejectMissingEmail() {
        LoginRequest request = new LoginRequest(
                null, "password123"
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("잘못된 이메일 형식 검증 실패")
    void rejectInvalidEmail() {
        LoginRequest request = new LoginRequest(
                "invalid-email", "password123"
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("비밀번호 누락 시 검증 실패")
    void rejectMissingPassword() {
        LoginRequest request = new LoginRequest(
                "test@example.com", null
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("8자 미만 비밀번호 검증 실패")
    void rejectShortPassword() {
        LoginRequest request = new LoginRequest(
                "test@example.com", "1234567"
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("72바이트 초과 비밀번호 검증 실패")
    void rejectLongPassword() {
        LoginRequest request = new LoginRequest(
                "test@example.com", "가".repeat(25)
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("비밀번호 로그 노출 방지")
    void maskPassword() {
        LoginRequest request = new LoginRequest(
                "test@example.com", "password123"
        );

        assertFalse(
                request.toString().contains("password123")
        );
    }
}