package com.theFit.domain.bodyprofile.model.dto;

import tools.jackson.databind.JsonNode;

public record AiBodyAnalysisRequest(

        String requestId,
        Integer surveyVersion,
        JsonNode surveyAnswers

) {
}