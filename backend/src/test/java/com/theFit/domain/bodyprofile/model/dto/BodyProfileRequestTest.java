package com.theFit.domain.bodyprofile.model.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BodyProfileRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {

        factory =
                Validation.buildDefaultValidatorFactory();

        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    @DisplayName("정상 체형 설문 요청")
    void validRequest() {

        BodyProfileRequest request =
                new BodyProfileRequest(1, validAnswers());

        assertTrue(
                validator.validate(request).isEmpty()
        );
    }

    @Test
    @DisplayName("설문 문항 누락 거절")
    void missingQuestion() {

        Map<String, String> answers = validAnswers();
        answers.remove("Q7");

        assertInvalid(1, answers);
    }

    @Test
    @DisplayName("추가 문항 입력 거절")
    void extraQuestion() {

        Map<String, String> answers = validAnswers();
        answers.put("Q8", "UNKNOWN");

        assertInvalid(1, answers);
    }

    @Test
    @DisplayName("잘못된 선택지 코드 거절")
    void invalidAnswer() {

        Map<String, String> answers = validAnswers();
        answers.put("Q2", "THICK");

        assertInvalid(1, answers);
    }

    @Test
    @DisplayName("소문자 응답 코드 거절")
    void lowercaseAnswer() {

        Map<String, String> answers = validAnswers();
        answers.put("Q1", "thin");

        assertInvalid(1, answers);
    }

    @Test
    @DisplayName("null 응답 거절")
    void nullAnswer() {

        Map<String, String> answers = validAnswers();
        answers.put("Q1", null);

        assertInvalid(1, answers);
    }

    @Test
    @DisplayName("빈 문자열 응답 거절")
    void emptyAnswer() {

        Map<String, String> answers = validAnswers();
        answers.put("Q1", "");

        assertInvalid(1, answers);
    }

    @Test
    @DisplayName("지원하지 않는 설문 버전 거절")
    void unsupportedVersion() {

        assertInvalid(3, validAnswers());
    }

    @Test
    @DisplayName("설문 버전 누락 거절")
    void missingVersion() {

        assertInvalid(null, validAnswers());
    }

    @Test
    @DisplayName("설문 응답 객체 누락 거절")
    void missingAnswers() {

        assertInvalid(1, null);
    }

    @Test
    @DisplayName("모든 문항 UNKNOWN 응답 허용")
    void allUnknownAnswers() {

        Map<String, String> answers = validAnswers();

        answers.replaceAll(
                (key, value) -> "UNKNOWN"
        );

        BodyProfileRequest request =
                new BodyProfileRequest(1, answers);

        assertTrue(
                validator.validate(request).isEmpty()
        );
    }

    private void assertInvalid(
            Integer version,
            Map<String, String> answers
    ) {

        BodyProfileRequest request =
                new BodyProfileRequest(version, answers);

        assertFalse(
                validator.validate(request).isEmpty()
        );
    }

    private Map<String, String> validAnswers() {

        return new HashMap<>(
                Map.of(
                        "Q1", "THIN",
                        "Q2", "SLOPED",
                        "Q3", "UNKNOWN",
                        "Q4", "UNKNOWN",
                        "Q5", "THIN_FLAT",
                        "Q6", "UNKNOWN",
                        "Q7", "UNKNOWN"
                )
        );
    }
}