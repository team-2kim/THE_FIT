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
        @Max(2)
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

    private static final Map<String, Set<String>> VALID_ANSWERS_V2 =
            Map.ofEntries(
                    Map.entry("Q1", Set.of(
                            "SHORT", "MEDIUM", "LONG", "UNKNOWN"
                    )),
                    Map.entry("Q2", Set.of(
                            "LEVEL", "SLIGHTLY_SLOPED", "CLEARLY_SLOPED", "UNKNOWN"
                    )),
                    Map.entry("Q3", Set.of(
                            "BARELY_VISIBLE", "SLIGHTLY_VISIBLE", "PROMINENT", "UNKNOWN"
                    )),
                    Map.entry("Q4", Set.of(
                            "BARELY_FELT", "SLIGHTLY_FELT", "CLEARLY_FELT", "UNKNOWN"
                    )),
                    Map.entry("Q5", Set.of(
                            "THICK", "MEDIUM", "THIN", "UNKNOWN"
                    )),
                    Map.entry("Q8", Set.of(
                            "ROUNDED", "SLIM_SMOOTH", "PROMINENT_JOINTS", "UNKNOWN"
                    )),
                    Map.entry("Q9", Set.of(
                            "THICK", "MEDIUM", "THIN_FLAT", "UNKNOWN"
                    )),
                    Map.entry("Q10", Set.of(
                            "BARELY_PROMINENT", "SLIGHTLY_PROMINENT", "PROMINENT", "UNKNOWN"
                    )),
                    Map.entry("Q13", Set.of(
                            "UPPER", "MIDDLE", "LOWER", "UNKNOWN"
                    )),
                    Map.entry("Q15", Set.of(
                            "BARELY_VISIBLE", "SLIGHTLY_VISIBLE", "PROMINENT", "UNKNOWN"
                    )),
                    Map.entry("Q17", Set.of(
                            "FIRM", "MEDIUM", "SOFT", "UNKNOWN"
                    )),
                    Map.entry("Q18", Set.of(
                            "UPPER_BODY", "LOWER_BODY", "BALANCED", "UNKNOWN"
                    )),
                    Map.entry("Q19", Set.of(
                            "UPPER_BODY", "LOWER_BODY", "BALANCED", "UNKNOWN"
                    )),
                    Map.entry("Q20", Set.of(
                            "UPPER_BODY", "LOWER_BODY", "BALANCED", "UNKNOWN"
                    ))
            );

    @JsonIgnore
    @AssertTrue(message = "체형 설문 응답이 올바르지 않습니다.")
    public boolean isSurveyAnswersValid() {

        if (surveyAnswers == null) {
            return false;
        }

        Map<String, Set<String>> validAnswers =
                Integer.valueOf(2).equals(surveyVersion)
                        ? VALID_ANSWERS_V2 : VALID_ANSWERS;

        // 문항 일치 여부 확인
        if (!surveyAnswers.keySet().equals(
                validAnswers.keySet()
        )) {
            return false;
        }

        // 문항별 응답 코드 확인
        return surveyAnswers.entrySet()
                .stream()
                .allMatch(entry ->
                        entry.getValue() != null
                                && validAnswers.get(entry.getKey())
                                .contains(entry.getValue())
                );
    }
}