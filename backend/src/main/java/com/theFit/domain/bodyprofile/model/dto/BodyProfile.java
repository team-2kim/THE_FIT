package com.theFit.domain.bodyprofile.model.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
public class BodyProfile {

    private Long memberId;
    private Integer surveyVersion;
    private String surveyAnswers;

    private String bodyType;
    private String bodyTags;
    private String typeScores;
    private String analysisText;
    private String classificationVersion;
    private String analysisStatus;

    private String analysisRequestId;
    private String holdReason;
    private String explanationSource;
    private String fallbackReason;

    private LocalDateTime analyzedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}