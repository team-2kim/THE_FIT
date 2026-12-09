package com.theFit.domain.member.model.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmailAvailabilityRequestTest {

    private static final ValidatorFactory factory =
            Validation.buildDefaultValidatorFactory();

    private static final Validator validator =
            factory.getValidator();

    @AfterAll
    static void closeFactory() {
        factory.close();
    }

    @Test
    @DisplayName("정상 이메일 입력")
    void validEmail() {
        EmailAvailabilityRequest request =
                new EmailAvailabilityRequest("fit@example.com");

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("이메일 대소문자 및 공백 정규화")
    void normalizeEmail() {
        EmailAvailabilityRequest request =
                new EmailAvailabilityRequest("  FIT@example.com  ");

        assertEquals("fit@example.com", request.email());
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("잘못된 이메일 형식 거절")
    void invalidEmail() {
        EmailAvailabilityRequest request =
                new EmailAvailabilityRequest("invalid-email");

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("null 및 빈 이메일 거절")
    void missingEmail() {
        assertFalse(validator.validate(
                new EmailAvailabilityRequest(null)
        ).isEmpty());

        assertFalse(validator.validate(
                new EmailAvailabilityRequest("")
        ).isEmpty());

        assertFalse(validator.validate(
                new EmailAvailabilityRequest("   ")
        ).isEmpty());
    }

    @Test
    @DisplayName("255자를 초과한 이메일 거절")
    void longEmail() {
        EmailAvailabilityRequest request =
                new EmailAvailabilityRequest(
                        "a".repeat(256) + "@example.com"
                );

        assertTrue(validator.validate(request).stream()
                .anyMatch(violation ->
                        violation.getConstraintDescriptor()
                                .getAnnotation()
                                .annotationType()
                                .equals(jakarta.validation.constraints.Size.class)
                ));
    }
}