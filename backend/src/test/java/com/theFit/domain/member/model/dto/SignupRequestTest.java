package com.theFit.domain.member.model.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SignupRequestTest {

    private static final ValidatorFactory factory =
            Validation.buildDefaultValidatorFactory();

    private static final Validator validator =
            factory.getValidator();

    @AfterAll
    static void closeFactory() {
        factory.close();
    }

    @Test
    void validSignupRequest() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void invalidEmail() {
        SignupRequest request = new SignupRequest(
                "invalid-email",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shortPassword() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "1234",
                "테스트회원",
                null,
                null
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void emptyNickname() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "Fit12345!",
                "",
                null,
                null
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void longNickname() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "Fit12345!",
                "가".repeat(21),
                null,
                null
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void passwordExceeds72Bytes() {
        SignupRequest request = new SignupRequest(
                "fit@example.com",
                "가".repeat(25),
                "테스트회원",
                null,
                null
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void normalizeEmail() {
        SignupRequest request = new SignupRequest(
                "  FIT@example.com  ",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        assertEquals("fit@example.com", request.email());
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void nullEmail() {
        SignupRequest request = new SignupRequest(
                null,
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void blankEmail() {
        SignupRequest request = new SignupRequest(
                "   ",
                "Fit12345!",
                "테스트회원",
                null,
                null
        );

        assertFalse(validator.validate(request).isEmpty());
    }
}