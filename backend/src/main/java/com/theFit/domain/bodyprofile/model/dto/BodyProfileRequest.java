package com.theFit.domain.bodyprofile.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

import java.util.Map;
import java.util.Set;

public record BodyProfileRequest(

        @NotNull
        @Min(1)
        @Max(1)
        Integer surveyVersion,

        @NotNull
        Map<String, String> surveyAnswers

) {

    private static final Map<String, Set<String>> VALID_ANSWERS =
            Map.of(
                    "Q1", Set.of(
                            "THIN", "MEDIUM", "THICK", "UNKNOWN"
                    ),
                    "Q2", Set.of(
                            "LEVEL", "SLOPED", "UNKNOWN"
                    ),
                    "Q3", Set.of(
                            "BARELY_VISIBLE", "VISIBLE",
                            "PROMINENT", "UNKNOWN"
                    ),
                    "Q4", Set.of(
                            "BARELY_VISIBLE", "PARTLY_VISIBLE",
                            "PROMINENT", "UNKNOWN"
                    ),
                    "Q5", Set.of(
                            "THIN_FLAT", "MEDIUM",
                            "THICK", "UNKNOWN"
                    ),
                    "Q6", Set.of(
                            "SHORT", "MEDIUM", "LONG", "UNKNOWN"
                    ),
                    "Q7", Set.of(
                            "SHORT", "MEDIUM", "LONG", "UNKNOWN"
                    )
            );

    @JsonIgnore
    @AssertTrue(message = "체형 설문 응답이 올바르지 않습니다.")
    public boolean isSurveyAnswersValid() {

        if (surveyAnswers == null) {
            return false;
        }

        // Q1~Q7 문항 일치 여부 확인
        if (!surveyAnswers.keySet().equals(
                VALID_ANSWERS.keySet()
        )) {
            return false;
        }

        // 문항별 응답 코드 확인
        return surveyAnswers.entrySet()
                .stream()
                .allMatch(entry ->
                        entry.getValue() != null
                                && VALID_ANSWERS.get(entry.getKey())
                                .contains(entry.getValue())
                );
    }
}